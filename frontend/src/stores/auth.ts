import { ref } from 'vue'
import { authApi, onUnauthorized, type AuthApi, type UserProfile } from '../api/auth'

export function createAuthStore(api: AuthApi = authApi) {
  const token = ref(sessionStorage.getItem('archive.accessToken'))
  const user = ref<UserProfile | null>(null)
  async function login(username: string, password: string) {
    const result = await api.login(username, password)
    token.value = result.accessToken
    user.value = result.user
    sessionStorage.setItem('archive.accessToken', result.accessToken)
  }
  async function restore() {
    if (!token.value) return
    try { user.value = await api.me() } catch { logout() }
  }
  function logout() {
    token.value = null
    user.value = null
    sessionStorage.removeItem('archive.accessToken')
  }
  return { token, user, login, restore, logout }
}
export const auth = createAuthStore()
onUnauthorized(auth.logout)
