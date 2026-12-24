import { beforeEach,describe,expect,it,vi } from 'vitest'
import { flushPromises,mount } from '@vue/test-utils'
import GrantForm from './GrantForm.vue'
const {grant}=vi.hoisted(()=>({grant:vi.fn()}))
vi.mock('../../api/loans',()=>({loansApi:{grant}}))
describe('GrantForm',()=>{
  beforeEach(()=>{vi.clearAllMocks();grant.mockResolvedValue(undefined)})
  it('confirms a selected grant period',async()=>{
    const view=mount(GrantForm,{props:{loanId:4}})
    await view.get('form').trigger('submit');await flushPromises()
    expect(grant).toHaveBeenCalledWith(4,expect.any(String),expect.any(String),'')
    expect(view.text()).toContain('已授权')
  })
  it('shows a retry message when granting fails',async()=>{
    grant.mockRejectedValueOnce(new Error('conflict'))
    const view=mount(GrantForm,{props:{loanId:4}})
    await view.get('form').trigger('submit');await flushPromises()
    expect(view.get('[role="alert"]').text()).toContain('授权未完成')
  })
})
