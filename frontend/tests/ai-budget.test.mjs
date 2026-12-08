import test from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { createRequire } from 'node:module'
import ts from 'typescript'
import { parse, compileScript, compileTemplate } from '@vue/compiler-sfc'
import * as vue from 'vue'
import { renderToString } from '@vue/server-renderer'

const require = createRequire(import.meta.url)
const root = new URL('../', import.meta.url)
const text = (path) => fs.readFileSync(new URL(path, root), 'utf8')
function evaluate(source, imports = {}) {
  const compiled = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText
  const exports = {}
  vm.runInNewContext(compiled, {
    exports, require: (name) => imports[name] ?? require(name), setTimeout, clearTimeout,
    AbortController, console,
  })
  return exports
}

function httpFixture(reply) {
  return evaluate(text('src/api/http.ts'), {
    axios: { create: () => ({ request: reply }), isAxiosError: (error) => error?.axios === true },
  })
}

test('HTTP 200 business 429 preserves the safe budget message', async () => {
  const api = httpFixture(async () => ({ data: { code: 429, message: '本轮 AI 解读额度已用完' } }))
  await assert.rejects(api.request({ url: '/synthetic' }), (error) =>
    error.status === 429 && error.message === api.aiBudgetExhaustedMessage)
})

test('HTTP 429 preserves budget message and unsafe server errors remain generic', async () => {
  const api = httpFixture(async () => { throw { axios: true, response: {
    status: 429, data: { message: '本轮 AI 解读额度已用完' },
  } } })
  await assert.rejects(api.request({}), (error) => error.status === 429
    && error.message === api.aiBudgetExhaustedMessage)
  const unsafe = httpFixture(async () => ({ data: { code: 500, message: 'synthetic internal stack' } }))
  await assert.rejects(unsafe.request({}), (error) => !error.message.includes('stack'))
})

function componentFixture(requestInterpretation) {
  const api = httpFixture(async () => { throw new Error('Unexpected HTTP request') })
  const { descriptor } = parse(text('src/components/ReadingInterpretation.vue'))
  const script = compileScript(descriptor, { id: 'budget-test' })
  const component = evaluate(script.content, {
    vue: { ...vue, watch: () => {}, onBeforeUnmount: () => {} },
    '@/api/http': api,
    '@/api/tarot': { requestInterpretation },
    '@/stores/app': { useAppStore: () => ({ session: { token: 'synthetic-only' } }) },
  }).default
  const state = component.setup({ sessionId: 'synthetic' }, { expose() {} })
  const template = compileTemplate({ source: descriptor.template.content, id: 'budget-test',
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.equal(template.errors.length, 0)
  const render = evaluate(template.code).render
  return { api, state, html: () => renderToString(vue.createSSRApp({
    render() { return render({}, [], {}, vue.proxyRefs(state), {}, {}) },
  })) }
}

test('rejected create shows budget notice without pending spinner or further polling', async () => {
  let calls = 0
  let api
  const fixture = componentFixture(async () => {
    calls++
    throw new api.ApiError(429, api.aiBudgetExhaustedMessage)
  })
  api = fixture.api
  fixture.state.task.value = { status: 'NONE' }
  await fixture.state.refresh('create')
  assert.equal(calls, 1)
  assert.equal(fixture.state.busy.value, false)
  const html = await fixture.html()
  assert.match(html, /本轮 AI 解读额度已用完/)
  assert.doesNotMatch(html, /等待开始|正在生成解读|生成 AI 解读<\/button>/)
})

test('Worker quota failure is terminal in UI and successful history still renders', async () => {
  const fixture = componentFixture(async () => ({ status: 'FAILED', errorCode: 'BUDGET_EXHAUSTED',
    retryable: true, content: null }))
  await fixture.state.refresh()
  let html = await fixture.html()
  assert.match(html, /本轮 AI 解读额度已用完/)
  assert.doesNotMatch(html, /等待开始|重新生成|已达到尝试上限/)
  fixture.state.task.value = { status: 'SUCCESS', content: { overallTheme: 'synthetic-theme',
    summary: 'synthetic-summary', cardInterpretations: [], connections: [], advice: [],
    reflectionQuestions: [], safetyNote: 'synthetic-note' } }
  html = await fixture.html()
  assert.match(html, /synthetic-theme/)
  assert.doesNotMatch(html, /本轮 AI 解读额度已用完/)
})
