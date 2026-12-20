<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { signIn, signUp } from '@/api/tarot'
import { errorMessage } from '@/api/http'
import { useAppStore } from '@/stores/app'

const router = useRouter()
const route = useRoute()
const registering = computed(() => route.name === 'register')
const app = useAppStore()
const username = ref('')
const password = ref('')
const confirmation = ref('')
const inviteCode = ref('')
const error = ref('')
const pending = ref(false)

watch(registering, () => {
  password.value = ''
  confirmation.value = ''
  inviteCode.value = ''
  error.value = ''
})

function safeRedirect() {
  const value = route.query.redirect
  if (typeof value !== 'string') return null
  if (!value.startsWith('/') || value.startsWith('//')) return null
  if (/^\/(login|register)(\?|$|\/)/.test(value)) return null
  return value
}

async function login() {
  if (pending.value || !username.value.trim() || !password.value) return
  if (registering.value && password.value !== confirmation.value) {
    error.value = '两次输入的密码不一致。'
    return
  }
  if (registering.value && new TextEncoder().encode(password.value).length > 72) {
    error.value = '密码的 UTF-8 编码不能超过 72 字节，请缩短密码。'
    return
  }
  pending.value = true
  error.value = ''
  try {
    app.startSession(await (registering.value
      ? signUp(username.value.trim(), password.value, inviteCode.value)
      : signIn(username.value.trim(), password.value)))
    password.value = ''
    confirmation.value = ''
    inviteCode.value = ''
    const redirect = safeRedirect()
    await router.replace(redirect ?? { name: 'home' })
  } catch (reason) {
    error.value = errorMessage(reason)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <main class="login-screen">
    <section class="login-panel" aria-labelledby="login-title">
      <span class="login-moon" aria-hidden="true">☾</span>
      <p class="brand-label">JAHUI</p>
      <h1 id="login-title">嘉卉 · 月下秘境</h1>
      <p v-if="registering">创建你的个人账号</p>
      <p v-else class="page-intro">在月光里，听见自己的声音。</p>
      <form class="form-stack" @submit.prevent="login">
        <label>
          <span>用户名</span>
          <input v-model="username" name="username" autocomplete="username" autocapitalize="none" spellcheck="false"
            :maxlength="registering ? 32 : 64" :pattern="registering ? '[a-zA-Z0-9_]{3,32}' : undefined"
            :disabled="pending" required />
          <small v-if="registering">3–32 位字母、数字或下划线</small>
        </label>
        <label>
          <span>密码</span>
          <input v-model="password" name="password" type="password"
            :autocomplete="registering ? 'new-password' : 'current-password'"
            :minlength="registering ? 8 : undefined" :maxlength="registering ? 64 : undefined"
            :disabled="pending" required />
          <small v-if="registering">8–64 个字符，UTF-8 编码最多 72 字节</small>
        </label>
        <label v-if="registering">
          <span>确认密码</span>
          <input v-model="confirmation" name="confirmation" type="password" autocomplete="new-password"
            :disabled="pending" required />
        </label>
        <label v-if="registering">
          <span>邀请码（公网测试版必填）</span>
          <input v-model="inviteCode" name="inviteCode" autocomplete="off" maxlength="128"
            :disabled="pending" />
        </label>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button class="primary" :disabled="pending" type="submit">
          {{ pending ? (registering ? '注册中…' : '登录中…') : (registering ? '注册并登录' : '登录') }}
        </button>
      </form>
      <RouterLink v-if="!pending"
        class="account-switch"
        :to="{ name: registering ? 'login' : 'register', query: typeof route.query.redirect === 'string' ? { redirect: route.query.redirect } : undefined }">
        {{ registering ? '已有账号？去登录' : '还没有账号？创建账号' }}
      </RouterLink>
      <p class="quiet-note">☾ 一段只属于你的安静时光</p>
    </section>
  </main>
</template>
