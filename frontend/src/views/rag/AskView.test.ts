import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({ ask: vi.fn() }))
vi.mock('../../api/rag', () => ({ ragApi: { ask: mocks.ask } }))

import AskView from './AskView.vue'

const supported = {
  answer: '保管期限为十年。', refused: false, traceId: 'trace-123', citations: [{
    archiveId: 12, archiveName: '采购合同档案', versionId: 3, versionLabel: '第 3 版',
    quote: '约定材料的保管期限为十年。', pageNumber: 8, paragraphStart: 2, paragraphEnd: 4, chunkId: 'chunk-1',
  }],
}

describe('AskView', () => {
  beforeEach(() => vi.resetAllMocks())

  it('shows helpful prompts, supports choosing one, and blocks an empty request', async () => {
    const view = mount(AskView)
    expect(view.text()).toContain('权限安全的档案问答')
    expect(view.find('button[disabled]').exists()).toBe(true)
    await view.get('.suggestion').trigger('click')
    expect((view.get('textarea').element as HTMLTextAreaElement).value).toContain('保管期限')
  })

  it('submits a question and renders the answer with exact source citations', async () => {
    mocks.ask.mockResolvedValue(supported)
    const view = mount(AskView)
    await view.get('textarea').setValue('采购合同的保管期限是多少？')
    await view.get('.ask-actions button').trigger('click')
    await flushPromises()

    expect(mocks.ask).toHaveBeenCalledWith({ question: '采购合同的保管期限是多少？' })
    expect(view.text()).toContain('保管期限为十年。')
    expect(view.text()).toContain('已核对引用')
    expect(view.text()).toContain('采购合同档案')
    expect(view.text()).toContain('约定材料的保管期限为十年。')
    expect(view.text()).toContain('trace-123')
  })

  it('renders an evidence-based refusal without inventing citation cards', async () => {
    mocks.ask.mockResolvedValue({ answer: '授权档案中没有足够依据。', refused: true, traceId: 'trace-r', citations: [] })
    const view = mount(AskView)
    await view.get('textarea').setValue('这个档案是否有补充附件？')
    await view.get('.ask-actions button').trigger('click')
    await flushPromises()
    expect(view.text()).toContain('证据不足')
    expect(view.text()).toContain('授权档案中没有足够依据。')
    expect(view.text()).toContain('本次没有找到达到回答标准的授权证据片段。')
    expect(view.find('.citation-card').exists()).toBe(false)
  })

  it.each([
    [401, '登录状态已失效'],
    [403, '没有可用于回答的档案授权'],
    [503, '问答服务暂时不可用'],
    [502, '问答服务暂时不可用'],
    [500, '暂时无法完成问答'],
  ])('shows a safe user message for HTTP %s', async (status, message) => {
    mocks.ask.mockRejectedValue({ response: { status } })
    const view = mount(AskView)
    await view.get('textarea').setValue('查看档案依据')
    await view.get('.ask-actions button').trigger('click')
    await flushPromises()
    expect(view.get('[role="alert"]').text()).toContain(message)
    expect(view.text()).not.toContain('response.data')
  })

  it('shows loading state, prevents duplicate submissions, then restores the button', async () => {
    let finish: ((value: typeof supported) => void) | undefined
    mocks.ask.mockReturnValue(new Promise((resolve) => { finish = resolve }))
    const view = mount(AskView)
    await view.get('textarea').setValue('列出档案的关键节点')
    await view.get('.ask-actions button').trigger('click')
    expect(view.get('[role="status"]').text()).toContain('正在查找授权范围内的档案')
    expect((view.get('.ask-actions button').element as HTMLButtonElement).disabled).toBe(true)
    finish?.(supported)
    await flushPromises()
    expect((view.get('.ask-actions button').element as HTMLButtonElement).disabled).toBe(false)
  })

  it('ignores a blank question even if submit is invoked directly', async () => {
    const view = mount(AskView)
    await view.get('textarea').trigger('keydown', { key: 'Enter', ctrlKey: true })
    expect(mocks.ask).not.toHaveBeenCalled()
  })
})
