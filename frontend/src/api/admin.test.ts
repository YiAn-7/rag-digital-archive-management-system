import {beforeEach,describe,expect,it,vi} from 'vitest'
const mocks=vi.hoisted(()=>({get:vi.fn(),post:vi.fn(),patch:vi.fn(),put:vi.fn(),callback:undefined as undefined|((request:{headers:Record<string,string>})=>{headers:Record<string,string>})}))
vi.mock('axios',()=>({default:{create:()=>({get:mocks.get,post:mocks.post,patch:mocks.patch,put:mocks.put,interceptors:{request:{use:(callback:typeof mocks.callback)=>{mocks.callback=callback}}}})}}))
import {adminApi} from './admin'
describe('adminApi',()=>{
 beforeEach(()=>{vi.resetAllMocks();sessionStorage.removeItem('archive.accessToken')})
 it('loads users, roles, audit events, citation ids, jobs, inventory and statistics',async()=>{
  mocks.get.mockImplementation(async(url:string)=>({data:{data:url.endsWith('/citations')?['chunk-1']:url.endsWith('/departments')?[{id:7,name:'综合档案部'}]:
   url.endsWith('/users')?[{id:1}]:url.endsWith('/roles')?[{id:2}]:url.endsWith('/audit')?[{id:3}]:
   url.endsWith('/index-jobs')?[{id:4}]:url.endsWith('/inventory')?[{id:5}]:{pendingApprovals:6}}}))
  await expect(adminApi.users()).resolves.toHaveLength(1);await expect(adminApi.roles()).resolves.toHaveLength(1);await expect(adminApi.departments()).resolves.toHaveLength(1)
  await expect(adminApi.audit()).resolves.toHaveLength(1);await expect(adminApi.auditCitations(3)).resolves.toEqual(['chunk-1'])
  await expect(adminApi.indexJobs()).resolves.toHaveLength(1);await expect(adminApi.inventory()).resolves.toHaveLength(1)
  await expect(adminApi.statistics()).resolves.toEqual({pendingApprovals:6})
  expect(mocks.get).toHaveBeenCalledWith('/admin/audit/3/citations')
 })
 it('writes role, account, retry and inventory operations with token authentication',async()=>{
  sessionStorage.setItem('archive.accessToken','admin-token');mocks.post.mockResolvedValue({data:{data:{}}})
  await adminApi.setEnabled(4,false);await adminApi.setDepartment(4,7);await adminApi.setRoles(4,[1,2]);await adminApi.retryIndex(9)
  await adminApi.recordInventory({archiveId:2,checkType:'INVENTORY',result:'OK'})
  expect(mocks.patch).toHaveBeenCalledWith('/admin/users/4/enabled',{enabled:false})
  expect(mocks.patch).toHaveBeenCalledWith('/admin/users/4/department',{departmentId:7})
  expect(mocks.put).toHaveBeenCalledWith('/admin/users/4/roles',{roleIds:[1,2]})
  expect(mocks.post).toHaveBeenCalledWith('/admin/operations/index-jobs/9/retry')
  expect(mocks.post).toHaveBeenCalledWith('/admin/operations/inventory',{archiveId:2,checkType:'INVENTORY',result:'OK'})
  expect(mocks.callback?.({headers:{}}).headers.Authorization).toBe('Bearer admin-token')
 })
})
