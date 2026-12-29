<script setup lang="ts">
import { ref } from 'vue'
import { ragApi, type AskResponse } from '../../api/rag'
import CitationCard from '../../components/rag/CitationCard.vue'

const question = ref('')
const answer = ref<AskResponse | null>(null)
const loading = ref(false)
const error = ref('')
const suggestions = [
  '这份档案的保管期限和归档要求是什么？',
  '档案材料中记录了哪些关键时间节点？',
  '总结这份档案的主要内容，并指出依据。',
]

function errorMessage(reason: unknown): string {
  const status = (reason as { response?: { status?: number } } | null)?.response?.status
  if (status === 401) return '登录状态已失效，请重新登录后继续。'
  if (status === 403) return '当前账号没有可用于回答的档案授权。'
  if (status === 503 || status === 502) return '问答服务暂时不可用，请稍后重试。'
  return '暂时无法完成问答，请稍后重试。'
}

async function ask() {
  const text = question.value.trim()
  if (!text || loading.value) return
  loading.value = true
  error.value = ''
  answer.value = null
  try {
    answer.value = await ragApi.ask({ question: text })
  } catch (reason) {
    error.value = errorMessage(reason)
  } finally {
    loading.value = false
  }
}

function useSuggestion(text: string) {
  question.value = text
}
</script>

<template>
  <main class="rag-page">
    <header class="topbar">
      <a class="brand" href="/"><span>档</span>数字档案中心</a>
      <nav aria-label="主导航"><a href="/archives">档案目录</a><a href="/loans">我的借阅</a><a class="current" href="/rag">智能问答</a></nav>
    </header>

    <section class="hero">
      <div class="eyebrow"><span class="sparkle">✦</span> 权限安全的档案问答</div>
      <h1>从授权档案中，<em>找到有依据的答案。</em></h1>
      <p>系统只会检索你当前有权访问的档案，并为回答标出原文位置。</p>
    </section>

    <section class="ask-panel" aria-label="提问">
      <label for="question">你的问题</label>
      <textarea id="question" v-model="question" maxlength="2000" rows="4" placeholder="例如：这份档案的保管期限和归档要求是什么？" @keydown.ctrl.enter.prevent="ask" @keydown.meta.enter.prevent="ask" />
      <div class="ask-actions"><span>{{ question.length }} / 2000 · Enter 换行，Ctrl/⌘ + Enter 提交</span><button :disabled="loading || !question.trim()" @click="ask"><span v-if="loading" class="spinner" aria-hidden="true" />{{ loading ? '正在检索与整理…' : '开始问答' }}<span v-if="!loading" aria-hidden="true">↗</span></button></div>
    </section>

    <section v-if="!answer && !error && !loading" class="suggestion-area" aria-label="问题示例">
      <p>可以这样问</p>
      <div class="suggestions"><button v-for="item in suggestions" :key="item" class="suggestion" @click="useSuggestion(item)">{{ item }}<span aria-hidden="true">↗</span></button></div>
    </section>

    <section v-if="loading" class="loading-state" role="status"><span class="loading-mark">✦</span><div><strong>正在查找授权范围内的档案</strong><p>整理证据与引用位置，请稍候。</p></div></section>
    <section v-if="error" class="error-state" role="alert"><span class="error-mark">!</span><div><strong>这次没有完成</strong><p>{{ error }}</p></div></section>

    <section v-if="answer" class="answer-area" aria-live="polite">
      <div class="answer-heading"><div><p>检索结果</p><h2>{{ answer.refused ? '暂时无法给出有依据的回答' : '回答' }}</h2></div><span :class="['status-pill', answer.refused ? 'refused' : 'supported']">{{ answer.refused ? '证据不足' : '已核对引用' }}</span></div>
      <article :class="['answer-card', answer.refused && 'refusal-card']"><p>{{ answer.answer }}</p><small v-if="answer.traceId">追踪编号：{{ answer.traceId }}</small></article>
      <div v-if="answer.citations.length" class="citations"><div class="section-heading"><h3>引用来源</h3><span>{{ answer.citations.length }} 条依据</span></div><CitationCard v-for="(citation, index) in answer.citations" :key="citation.chunkId" :citation="citation" :index="index" /></div>
      <p v-else-if="answer.refused" class="no-citations">本次没有找到达到回答标准的授权证据片段。</p>
    </section>

    <footer>回答依据当前可访问的档案片段生成。授权变化会在下一次提问时重新检查。</footer>
  </main>
</template>

<style scoped>
.rag-page{min-height:100vh;padding:0 clamp(1rem,5vw,5rem) 2.5rem;color:#203149;background:radial-gradient(ellipse at 50% 0%,#eaf2ff 0,transparent 36rem),#f6f8fb;font-family:Inter,"Microsoft YaHei",sans-serif}.topbar{display:flex;align-items:center;justify-content:space-between;min-height:4.5rem;border-bottom:1px solid #e3e9f1}.brand{display:flex;align-items:center;gap:.65rem;color:#203149;font-size:.93rem;font-weight:700;text-decoration:none}.brand span{display:grid;place-items:center;width:2rem;height:2rem;border-radius:8px;color:white;background:#245db2}.topbar nav{display:flex;gap:.45rem}.topbar nav a{padding:.55rem .8rem;border-radius:8px;color:#62728a;font-size:.86rem;text-decoration:none}.topbar nav a:hover,.topbar nav .current{color:#245db2;background:#eaf1fc}.hero{max-width:760px;margin:3.5rem auto 2rem;text-align:center}.eyebrow{display:inline-flex;align-items:center;gap:.45rem;color:#3268b1;font-size:.79rem;font-weight:650}.sparkle{color:#658dc8}.hero h1{margin:1rem 0 .8rem;font-size:clamp(1.7rem,4vw,2.55rem);line-height:1.25;letter-spacing:-.035em}.hero h1 em{color:#316ab6;font-style:normal}.hero>p{margin:0;color:#708098;font-size:.95rem;line-height:1.65}.ask-panel,.answer-card,.citation-card{box-shadow:0 8px 32px #2c4c7410}.ask-panel{max-width:850px;margin:0 auto;padding:1.25rem 1.35rem 1rem;background:#fff;border:1px solid #dfe6ef;border-radius:16px}.ask-panel label{display:block;margin-bottom:.7rem;color:#43546b;font-size:.87rem;font-weight:650}.ask-panel textarea{display:block;width:100%;resize:vertical;min-height:6.5rem;padding:.8rem .85rem;border:1px solid #dfe5ed;border-radius:10px;color:#203149;background:#fbfcfe;font:inherit;font-size:.96rem;line-height:1.6;outline:none}.ask-panel textarea:focus{border-color:#6c98d4;box-shadow:0 0 0 3px #dce9fb}.ask-panel textarea::placeholder{color:#a1acbb}.ask-actions{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin-top:.75rem}.ask-actions>span{color:#8995a5;font-size:.76rem}.ask-actions button{display:flex;align-items:center;justify-content:center;gap:.5rem;min-width:8.3rem;padding:.65rem .95rem;border:0;border-radius:9px;color:white;background:#245db2;font:inherit;font-size:.85rem;font-weight:650;cursor:pointer;transition:background .15s,transform .15s}.ask-actions button:hover:not(:disabled){background:#194f9f;transform:translateY(-1px)}.ask-actions button:disabled{opacity:.48;cursor:not-allowed}.spinner{width:.8rem;height:.8rem;border:2px solid #ffffff66;border-top-color:#fff;border-radius:50%;animation:spin .75s linear infinite}@keyframes spin{to{transform:rotate(360deg)}}.suggestion-area,.answer-area{max-width:850px;margin:1.7rem auto 0}.suggestion-area>p{margin:0 0 .7rem;color:#78869a;font-size:.8rem;font-weight:650}.suggestions{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:.7rem}.suggestion{display:flex;justify-content:space-between;align-items:flex-start;gap:.6rem;min-height:4rem;padding:.8rem .85rem;border:1px solid #e1e7ef;border-radius:10px;color:#53647c;background:#ffffffa8;text-align:left;font:inherit;font-size:.8rem;line-height:1.5;cursor:pointer}.suggestion:hover{border-color:#a6c1e4;color:#245db2;background:#fff}.suggestion span{flex:none;color:#8aa8d0}.loading-state,.error-state{display:flex;gap:.85rem;align-items:flex-start;max-width:850px;margin:1.5rem auto;padding:1rem 1.1rem;border:1px solid #dfe6ef;border-radius:12px;background:#fff}.loading-mark,.error-mark{display:grid;place-items:center;flex:none;width:1.8rem;height:1.8rem;border-radius:50%;color:#316ab6;background:#edf3fc;font-weight:700}.loading-state strong,.error-state strong{font-size:.88rem}.loading-state p,.error-state p{margin:.3rem 0 0;color:#77859a;font-size:.85rem}.error-state{border-color:#f0d9d5;background:#fffafa}.error-mark{color:#9e453c;background:#faeae7}.answer-heading{display:flex;justify-content:space-between;align-items:flex-end;gap:1rem;margin-bottom:.8rem}.answer-heading p{margin:0 0 .2rem;color:#7c899c;font-size:.76rem}.answer-heading h2{margin:0;font-size:1.28rem}.status-pill{padding:.35rem .65rem;border-radius:20px;font-size:.75rem;font-weight:650}.status-pill.supported{color:#26745a;background:#e7f5ef}.status-pill.refused{color:#986a21;background:#fff3dc}.answer-card{padding:1.2rem 1.3rem;border:1px solid #e1e7ef;border-radius:12px;background:white}.answer-card p{margin:0;color:#30425b;line-height:1.8;white-space:pre-wrap}.answer-card small{display:block;margin-top:.9rem;color:#9aa5b3;font-size:.72rem}.refusal-card{border-color:#f0e3c8;background:#fffdf9}.citations{display:grid;gap:.7rem;margin-top:1.3rem}.section-heading{display:flex;align-items:center;gap:.65rem;margin-bottom:.1rem}.section-heading h3{margin:0;font-size:.95rem}.section-heading span{color:#8491a3;font-size:.76rem}.no-citations{margin:.75rem 0;color:#8995a5;font-size:.8rem}footer{max-width:850px;margin:2rem auto 0;padding-top:1rem;border-top:1px solid #e5eaf0;color:#9aa5b3;font-size:.75rem;text-align:center}@media(max-width:700px){.rag-page{padding:0 1rem 2rem}.topbar{align-items:flex-start;flex-direction:column;gap:.7rem;padding:1rem 0}.topbar nav{width:100%;flex-wrap:wrap}.topbar nav a{padding:.45rem .65rem}.hero{margin:2.5rem auto 1.5rem}.suggestions{grid-template-columns:1fr}.ask-actions{align-items:flex-start;flex-direction:column}.ask-actions button{align-self:flex-end}.answer-heading{align-items:flex-start}.answer-heading h2{font-size:1.1rem}}
</style>
