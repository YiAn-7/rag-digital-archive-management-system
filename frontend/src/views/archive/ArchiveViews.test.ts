import { expect,it,vi } from 'vitest'
import { mount } from '@vue/test-utils'
vi.mock('../../api/archives',()=>({archivesApi:{list:vi.fn().mockResolvedValue({records:[{id:1,title:'年鉴',category:'综合',status:'AVAILABLE'}],total:21,page:0,size:20}),detail:vi.fn().mockResolvedValue({id:1,title:'年鉴',category:'综合',description:'摘要',status:'AVAILABLE',rowVersion:1,currentVersionId:2,versions:[{id:2,versionNumber:1,filename:'report.pdf',status:'PENDING_REVIEW',createdAt:'2026-01-01'}]}),create:vi.fn(),update:vi.fn(),upload:vi.fn(),submit:vi.fn(),approve:vi.fn()}}))
vi.mock('vue-router',()=>({useRoute:()=>({params:{id:'1'},query:{}}),useRouter:()=>({push:vi.fn()}),RouterLink:{template:'<a><slot/></a>'}}))
import ArchiveListView from './ArchiveListView.vue'
import ArchiveDetailView from './ArchiveDetailView.vue'
import ArchiveEditorView from './ArchiveEditorView.vue'
import { archivesApi } from '../../api/archives'
it('renders archive directory metadata and status',async()=>{const view=mount(ArchiveListView,{global:{components:{RouterLink:{template:'<a><slot/></a>'}}}});await vi.waitFor(()=>expect(view.text()).toContain('年鉴'));expect(view.text()).toContain('AVAILABLE')})
it('requests the next metadata page when navigating',async()=>{const view=mount(ArchiveListView,{global:{components:{RouterLink:{template:'<a><slot/></a>'}}}});await vi.waitFor(()=>expect(view.text()).toContain('年鉴'));await view.get('nav button:last-child').trigger('click');await vi.waitFor(()=>expect(archivesApi.list).toHaveBeenCalledWith('',1,20))})
it('renders version timeline without file body or physical path',async()=>{const view=mount(ArchiveDetailView,{global:{components:{RouterLink:{template:'<a><slot/></a>'}}}});await vi.waitFor(()=>expect(view.text()).toContain('report.pdf'));expect(view.text()).toContain('批准此版本');expect(view.text()).not.toContain('D:/')})
it('provides required metadata fields',()=>{const view=mount(ArchiveEditorView,{global:{components:{RouterLink:{template:'<a><slot/></a>'}}}});expect(view.find('input[required]').exists()).toBe(true);expect(view.text()).toContain('编辑档案')})
