import { beforeEach, describe, expect, it, vi } from 'vitest'

const {get,post,use,interceptor}=vi.hoisted(()=>({get:vi.fn(),post:vi.fn(),use:vi.fn(),interceptor:{callback:undefined as undefined|((request:{headers:Record<string,string>})=>{headers:Record<string,string>})}}))
vi.mock('axios',()=>({default:{create:()=>({get,post,interceptors:{request:{use:(callback:(request:{headers:Record<string,string>})=>{headers:Record<string,string>})=>{interceptor.callback=callback;use(callback)}}}})}}))
import { loansApi } from './loans'

describe('loansApi',()=>{
  beforeEach(()=>{vi.clearAllMocks();get.mockResolvedValue({data:{data:[]}});post.mockResolvedValue({data:{data:{id:12}}})})
  it('sends bearer credentials and loads employee and stage-specific lists',async()=>{
    sessionStorage.setItem('archive.accessToken','token-1')
    expect(interceptor.callback?.({headers:{}}).headers.Authorization).toBe('Bearer token-1')
    sessionStorage.removeItem('archive.accessToken')
    expect(interceptor.callback?.({headers:{}}).headers.Authorization).toBeUndefined()
    await loansApi.mine();await loansApi.inbox('ADMIN')
    expect(get).toHaveBeenNthCalledWith(1,'/loans/mine')
    expect(get).toHaveBeenNthCalledWith(2,'/loans/inbox',{params:{stage:'ADMIN'}})
  })
  it('sends the request and renewal decision payloads',async()=>{
    await loansApi.request({archiveId:8,reason:'review'})
    await loansApi.renew(12,{archiveId:8,versionId:3,reason:'renew'})
    await loansApi.leaderDecision(12,true,'approved')
    await loansApi.grant(12,'start','expiry','limited')
    await loansApi.reject(12,'declined')
    await loansApi.returnLoan(12)
    expect(post).toHaveBeenNthCalledWith(1,'/loans',{archiveId:8,reason:'review'})
    expect(post).toHaveBeenNthCalledWith(2,'/loans/12/renewal',{archiveId:8,versionId:3,reason:'renew'})
    expect(post).toHaveBeenNthCalledWith(3,'/loans/12/leader-decision',{approved:true,comment:'approved'})
    expect(post).toHaveBeenNthCalledWith(4,'/loans/12/grant',{startsAt:'start',expiresAt:'expiry',comment:'limited'})
    expect(post).toHaveBeenNthCalledWith(6,'/loans/12/return')
  })
})
