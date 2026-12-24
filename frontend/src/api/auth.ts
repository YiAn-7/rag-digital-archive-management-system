import axios, { type AxiosResponse } from 'axios'

export interface UserProfile { id: number; name: string; departmentId: number | null; roles: string[] }
export interface LoginResult { accessToken: string; expiresAt: string; user: UserProfile }
export interface AuthApi { login(username: string, password: string): Promise<LoginResult>; me(): Promise<UserProfile> }
const client = axios.create({ baseURL: '/api/v1', timeout: 10000 })
let unauthorized = () => sessionStorage.removeItem('archive.accessToken')
export function onUnauthorized(handler: () => void) { unauthorized = handler }
client.interceptors.request.use((request) => {
  const token = sessionStorage.getItem('archive.accessToken')
  if (token && request.url !== '/auth/login') request.headers.Authorization = `Bearer ${token}`
  return request
})
client.interceptors.response.use((response) => response, (error: unknown) => {
  if (axios.isAxiosError(error) && error.response?.status === 401) unauthorized()
  return Promise.reject(error)
})
function data<T>(response: AxiosResponse<{ data: T }>): T { return response.data.data }
export const authApi: AuthApi = {
  async login(username, password) { return data(await client.post<{ data: LoginResult }>('/auth/login', { username, password })) },
  async me() { return data(await client.get<{ data: UserProfile }>('/auth/me')) },
}
