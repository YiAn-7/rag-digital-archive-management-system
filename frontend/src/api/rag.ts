import axios from 'axios'

const http = axios.create({ baseURL: '/api/v1' })
http.interceptors.request.use((request) => {
  const token = sessionStorage.getItem('archive.accessToken')
  if (token) request.headers.Authorization = `Bearer ${token}`
  return request
})

export interface AskRequest {
  question: string
  archiveIds?: number[]
  versionId?: number
}

export interface Citation {
  archiveId: number
  archiveName: string
  versionId: number
  versionLabel: string
  quote: string
  pageNumber: number
  paragraphStart: number
  paragraphEnd: number
  chunkId: string
}

export interface AskResponse {
  answer: string
  refused: boolean
  citations: Citation[]
  traceId: string
}

export const ragApi = {
  async ask(input: AskRequest): Promise<AskResponse> {
    const response = await http.post<{ code: string; message: string; data: AskResponse; traceId: string }>('/rag/ask', input)
    return response.data.data
  },
}
