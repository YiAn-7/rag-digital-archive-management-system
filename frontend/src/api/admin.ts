import axios from 'axios'

const http=axios.create({baseURL:'/api/v1'})
http.interceptors.request.use((request)=>{const token=sessionStorage.getItem('archive.accessToken');if(token)request.headers.Authorization=`Bearer ${token}`;return request})
const data=<T,>(response:{data:{data:T}}):T=>response.data.data
export interface AdminUser {id:number;username:string;enabled:boolean;departmentId:number|null;department:string|null;roles:string}
export interface AdminRole {id:number;code:string;name:string;userCount:number}
export interface AdminDepartment {id:number;name:string;parentId:number|null}
export interface AuditEvent {id:number;actorId:number|null;username:string|null;action:string;targetType:string;targetId:number|null;result:string;traceId:string;createdAt:string}
export interface IndexJob {id:number;versionId:number;archiveId:number;title:string;status:string;retryCount:number;errorSummary:string|null;createdAt:string}
export interface InventoryRecord {id:number;archiveId:number;title:string;versionId:number|null;checkType:string;result:string;note:string|null;actor:string;createdAt:string}
export interface Statistics {archiveStatuses:Array<{status:string;count:number}>;categories:Array<{category:string;count:number}>;pendingApprovals:number;activeLoans:number;overdueLoans:number}
export const adminApi={
 async users(){return data(await http.get('/admin/users')) as AdminUser[]},
 async roles(){return data(await http.get('/admin/roles')) as AdminRole[]},
 async departments(){return data(await http.get('/admin/departments')) as AdminDepartment[]},
 async setEnabled(id:number,enabled:boolean){await http.patch(`/admin/users/${id}/enabled`,{enabled})},
 async setDepartment(id:number,departmentId:number|null){await http.patch(`/admin/users/${id}/department`,{departmentId})},
 async setRoles(id:number,roleIds:number[]){await http.put(`/admin/users/${id}/roles`,{roleIds})},
 async audit(){return data(await http.get('/admin/audit',{params:{page:0,size:100}})) as AuditEvent[]},
 async auditCitations(eventId:number){return data(await http.get(`/admin/audit/${eventId}/citations`)) as string[]},
 async indexJobs(){return data(await http.get('/admin/operations/index-jobs',{params:{page:0,size:100}})) as IndexJob[]},
 async retryIndex(jobId:number){await http.post(`/admin/operations/index-jobs/${jobId}/retry`)},
 async inventory(){return data(await http.get('/admin/operations/inventory',{params:{page:0,size:100}})) as InventoryRecord[]},
 async recordInventory(input:{archiveId:number;versionId?:number;checkType:string;result:string;note?:string}){await http.post('/admin/operations/inventory',input)},
 async statistics(){return data(await http.get('/admin/statistics')) as Statistics},
}
