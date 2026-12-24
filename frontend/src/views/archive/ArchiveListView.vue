<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { archivesApi, type Archive } from '../../api/archives'
const rows=ref<Archive[]>([]), query=ref(''), error=ref('')
async function load(){ try { rows.value=await archivesApi.list(query.value) } catch { error.value='档案目录暂时无法加载' } }
onMounted(load)
</script>
<template><main class="page"><header><div><p>档案管理 / 目录</p><h1>档案目录</h1></div><RouterLink class="primary" to="/archives/new">新建档案</RouterLink></header><section class="panel"><form @submit.prevent="load"><label for="search">搜索档案</label><input id="search" v-model="query" placeholder="输入档案名称"><button>搜索</button></form><p v-if="error" role="alert">{{error}}</p><table><thead><tr><th>档案名称</th><th>分类</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="a in rows" :key="a.id"><td>{{a.title}}</td><td>{{a.category||'—'}}</td><td>{{a.status}}</td><td><RouterLink :to="`/archives/${a.id}`">查看详情</RouterLink></td></tr></tbody></table><p v-if="!rows.length&&!error">暂无档案记录</p></section></main></template>
<style scoped>.page{max-width:1100px;margin:auto;padding:2rem;color:#203149}header{display:flex;justify-content:space-between;align-items:center}header p{color:#8390a0}h1{font-size:1.5rem}.panel{margin-top:1.4rem;padding:1.4rem;background:white;border:1px solid #e5eaf0;border-radius:10px}form{display:flex;gap:.7rem;align-items:center;margin-bottom:1rem}input{padding:.6rem;border:1px solid #ccd5e1;border-radius:5px}button,.primary{padding:.65rem 1rem;border:0;border-radius:6px;background:#245db2;color:white;text-decoration:none}table{width:100%;border-collapse:collapse;text-align:left}th,td{padding:.9rem;border-bottom:1px solid #edf0f4}@media(max-width:600px){.page{padding:1rem}form{align-items:stretch;flex-direction:column}table{font-size:.85rem}}</style>
