import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * 应用级状态(骨架占位,后续按业务域拆分 store)。
 */
export const useAppStore = defineStore('app', () => {
  const appName = ref('MoonTarot')

  return { appName }
})
