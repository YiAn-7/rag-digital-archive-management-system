import axios from 'axios'
const http = axios.create({ baseURL: '/api/v1' })
http.interceptors.request.use((request) => { const token = sessionStorage.getItem('archive.accessToken'); if (token) request.headers.Authorization = `Bearer ${token}`; return request })
export interface Loan { id:number; archiveId:number; title:string; versionId:number; renewalOf:number|null; reason:string; status:string; rowVersion:number; createdAt:string; expiresAt:string|null; leaderDecision?:string; leaderComment?:string; adminDecision?:string; adminComment?:string }
export interface InboxLoan { id:number; userId:number; username:string; archiveId:number; title:string; reason:string; status:string; rowVersion:number }
const data = <T,>(response:{data:{data:T}}):T => response.data.data
export const loansApi = {
  async mine() { return data(await http.get<never,{data:{data:Loan[]}}>('/loans/mine')) },
  async inbox(stage:'LEADER'|'ADMIN') { return data(await http.get<never,{data:{data:InboxLoan[]}}>('/loans/inbox',{params:{stage}})) },
  async request(input:{archiveId:number;versionId?:number;reason:string}) { return data(await http.post<never,{data:{data:{id:number}}}>('/loans',input)) },
  async renew(id:number,input:{archiveId:number;versionId?:number;reason:string}) { return data(await http.post<never,{data:{data:{id:number}}}>(`/loans/${id}/renewal`,input)) },
  async leaderDecision(id:number,approved:boolean,comment:string) { await http.post(`/loans/${id}/leader-decision`,{approved,comment}) },
  async grant(id:number,startsAt:string,expiresAt:string,comment:string) { await http.post(`/loans/${id}/grant`,{startsAt,expiresAt,comment}) },
  async reject(id:number,comment:string) { await http.post(`/loans/${id}/reject`,{comment}) },
  async returnLoan(id:number) { await http.post(`/loans/${id}/return`) },
}
