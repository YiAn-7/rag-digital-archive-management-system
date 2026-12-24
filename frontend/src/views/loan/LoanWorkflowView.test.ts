import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MyLoansView from './MyLoansView.vue'
import ApprovalInboxView from './ApprovalInboxView.vue'

const { mine, request, renew, returnLoan, inbox, decision, grant, reject, archiveList,stage } = vi.hoisted(() => ({
  mine:vi.fn(),request:vi.fn(),renew:vi.fn(),returnLoan:vi.fn(),inbox:vi.fn(),decision:vi.fn(),grant:vi.fn(),reject:vi.fn(),archiveList:vi.fn(),stage:{value:'LEADER'},
}))
vi.mock('../../api/loans',()=>({loansApi:{mine,inbox,request,renew,returnLoan,leaderDecision:decision,grant,reject}}))
vi.mock('../../api/archives',()=>({archivesApi:{list:archiveList}}))
vi.mock('vue-router',()=>({useRoute:()=>({meta:{stage:stage.value}})}))

describe('loan workflow views',()=>{
  beforeEach(()=>{vi.clearAllMocks();stage.value='LEADER';mine.mockResolvedValue([]);archiveList.mockResolvedValue({records:[{id:7,title:'可阅档案',status:'AVAILABLE'}]});inbox.mockResolvedValue([])})
  it('submits employee requests and renders approval progress',async()=>{
    mine.mockResolvedValue([{id:1,archiveId:7,title:'可阅档案',versionId:2,renewalOf:null,reason:'查阅',status:'PENDING_ADMIN',rowVersion:1,createdAt:'2026-01-01',expiresAt:null,leaderDecision:'APPROVE',leaderComment:'同意'}])
    const view=mount(MyLoansView);await flushPromises()
    expect(view.text()).toContain('负责人 APPROVE')
    await view.get('select').setValue(7);await view.get('textarea').setValue('科研查阅');await view.get('form').trigger('submit');await flushPromises()
    expect(request).toHaveBeenCalledWith({archiveId:7,reason:'科研查阅'})
  })
  it('returns and renews an active loan through new requests',async()=>{
    mine.mockResolvedValue([{id:4,archiveId:7,title:'档案',versionId:2,renewalOf:null,reason:'研究',status:'ACTIVE',rowVersion:1,createdAt:'2026-01-01',expiresAt:'2026-01-08'}])
    const view=mount(MyLoansView);await flushPromises()
    await view.get('article button').trigger('click');await flushPromises()
    expect(returnLoan).toHaveBeenCalledWith(4)
    await view.get('.secondary').trigger('click');await flushPromises()
    expect(renew).toHaveBeenCalledWith(4,{archiveId:7,versionId:2,reason:'续借申请'})
  })
  it('submits the leader decision and refreshes inbox',async()=>{
    inbox.mockResolvedValue([{id:9,userId:101,username:'employee',archiveId:7,title:'申请',reason:'检索',status:'PENDING_LEADER',rowVersion:0}])
    const view=mount(ApprovalInboxView);await flushPromises();await view.get('textarea').setValue('通过');await view.get('button').trigger('click');await flushPromises()
    expect(decision).toHaveBeenCalledWith(9,true,'通过')
  })
  it('allows leader rejection and archive administrator grant or rejection',async()=>{
    inbox.mockResolvedValue([{id:10,userId:101,username:'employee',archiveId:7,title:'申请',reason:'检索',status:'PENDING_LEADER',rowVersion:0}])
    const leader=mount(ApprovalInboxView);await flushPromises();await leader.get('button.reject').trigger('click');await flushPromises()
    expect(decision).toHaveBeenCalledWith(10,false,'')
    stage.value='ADMIN';inbox.mockResolvedValue([{id:11,userId:101,username:'employee',archiveId:7,title:'申请',reason:'研究',status:'PENDING_ADMIN',rowVersion:1}])
    const admin=mount(ApprovalInboxView);await flushPromises();await admin.get('input').setValue(14);await admin.get('button:not(.reject)').trigger('click');await flushPromises()
    expect(grant).toHaveBeenCalledWith(11,expect.any(String),expect.any(String),'')
    await admin.get('button.reject').trigger('click');await flushPromises()
    expect(reject).toHaveBeenCalledWith(11,'')
  })
  it('reports errors from inbox and request lists',async()=>{
    inbox.mockRejectedValueOnce(new Error('offline'))
    const approval=mount(ApprovalInboxView);await flushPromises();expect(approval.get('[role="alert"]').text()).toContain('待办')
    mine.mockRejectedValueOnce(new Error('offline'))
    const employee=mount(MyLoansView);await flushPromises();expect(employee.get('[role="alert"]').text()).toContain('页面')
  })
})
