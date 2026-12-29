import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import CitationCard from './CitationCard.vue'

const citation = {
  archiveId: 12, archiveName: '采购合同档案', versionId: 3, versionLabel: '第 3 版',
  quote: '约定材料的保管期限为十年。', pageNumber: 8, paragraphStart: 2, paragraphEnd: 4, chunkId: 'chunk-1',
}

it('shows a linked source, exact quote, and a multi-paragraph location', () => {
  const view = mount(CitationCard, { props: { citation, index: 1 } })
  expect(view.get('a').attributes('href')).toBe('/archives/12')
  expect(view.text()).toContain('采购合同档案')
  expect(view.text()).toContain('第 3 版')
  expect(view.text()).toContain('第 8 页 · 段落 2–4')
  expect(view.text()).toContain(citation.quote)
  expect(view.text()).toContain('2')
})

it('shows a single paragraph without a redundant range', () => {
  const view = mount(CitationCard, { props: { citation: { ...citation, paragraphEnd: 2 }, index: 0 } })
  expect(view.text()).toContain('第 8 页 · 段落 2')
  expect(view.text()).not.toContain('段落 2–2')
})
