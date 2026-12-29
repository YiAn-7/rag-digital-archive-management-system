<script setup lang="ts">
import type { Citation } from '../../api/rag'

defineProps<{ citation: Citation; index: number }>()
</script>

<template>
  <article class="citation-card">
    <div class="citation-heading">
      <span class="citation-index">{{ index + 1 }}</span>
      <div class="citation-title">
        <a :href="`/archives/${citation.archiveId}`">{{ citation.archiveName }}</a>
        <span>{{ citation.versionLabel }}</span>
      </div>
      <span class="citation-position">第 {{ citation.pageNumber }} 页 · 段落 {{ citation.paragraphStart }}<template v-if="citation.paragraphEnd !== citation.paragraphStart">–{{ citation.paragraphEnd }}</template></span>
    </div>
    <blockquote>{{ citation.quote }}</blockquote>
  </article>
</template>

<style scoped>
.citation-card{padding:1rem 1.1rem;background:#fff;border:1px solid #e3e9f1;border-radius:12px}.citation-heading{display:flex;align-items:center;gap:.7rem}.citation-index{display:grid;place-items:center;flex:0 0 1.8rem;height:1.8rem;color:#245db2;background:#edf3fc;border-radius:50%;font-size:.82rem;font-weight:700}.citation-title{display:flex;align-items:baseline;gap:.55rem;min-width:0}.citation-title a{overflow:hidden;color:#203149;font-size:.92rem;font-weight:650;text-decoration:none;text-overflow:ellipsis;white-space:nowrap}.citation-title a:hover{color:#245db2}.citation-title span,.citation-position{color:#748299;font-size:.78rem}.citation-position{margin-left:auto;white-space:nowrap}blockquote{margin:.8rem 0 0;padding-left:.8rem;color:#50627a;border-left:2px solid #b9cdea;font-size:.9rem;line-height:1.7;white-space:pre-wrap}@media(max-width:650px){.citation-heading{align-items:flex-start;flex-wrap:wrap}.citation-position{width:100%;margin-left:2.5rem}}
</style>
