import axios from 'axios'
const http = axios.create({ baseURL: '/api/v1' })
http.interceptors.request.use((request) => { const token = sessionStorage.getItem('archive.accessToken'); if (token) request.headers.Authorization = `Bearer ${token}`; return request })
export interface ArchiveVersion { id:number; versionNumber:number; filename:string; status:string; createdAt:string }
export interface Archive { id:number; title:string; description:string|null; category:string|null; status:string; currentVersionId:number|null; rowVersion:number; versions?:ArchiveVersion[] }
export interface ArchivePage<T> { records:T[]; total:number; page:number; size:number }
const data = <T,>(response:{data:{data:T}}):T => response.data.data
export const archivesApi = {
  async list(q='',page=0,size=20) { return data(await http.get<never, {data:{data:ArchivePage<Archive>}}>('/archives',{params:{q,page,size}})) },
  async detail(id:number) { return data(await http.get<never,{data:{data:Archive}}>('/archives/'+id)) },
  async create(input:Pick<Archive,'title'|'description'|'category'>) { return data(await http.post<never,{data:{data:{id:number}}}>('/archives',input)) },
  async update(a:Archive) { await http.put(`/archives/${a.id}`,{title:a.title,description:a.description,category:a.category},{params:{rowVersion:a.rowVersion}}) },
  async upload(id:number,file:File) { const form=new FormData();form.append('file',file);return data(await http.post<never,{data:{data:ArchiveVersion}}>(`/archives/${id}/versions`,form)) },
  async submit(id:number) { await http.post(`/archives/${id}/submit-review`) },
  async approve(id:number,versionId:number) { await http.post(`/archives/${id}/approve`,null,{params:{versionId}}) },
}
