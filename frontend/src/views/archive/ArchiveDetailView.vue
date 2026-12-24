<script setup lang="ts">
import { onMounted, ref } from 'vue';import { useRoute } from 'vue-router';import { archivesApi,type Archive } from '../../api/archives'
const route=useRoute(), archive=ref<Archive>(), error=ref(''), file=ref<File>()
async function load(){try{archive.value=await archivesApi.detail(Number(route.params.id))}catch{error.value='档案详情暂时无法加载'}}
onMounted(load)
async function upload(){if(file.value){await archivesApi.upload(Number(route.params.id),file.value);await load()}}
async function submit(){await archivesApi.submit(Number(route.params.id));await load()}
async function approve(versionId:number){await archivesApi.approve(Number(route.params.id),versionId);await load()}
</script>
<template><main class="detail"><RouterLink to="/archives">← 返回目录</RouterLink><p v-if="error" role="alert">{{error}}</p><template v-if="archive"><header><div><p>档案详情</p><h1>{{archive.title}}</h1></div><span>{{archive.status}}</span></header><section class="panel"><h2>基本信息</h2><p>分类：{{archive.category||'—'}}</p><p>摘要：{{archive.description||'—'}}</p><RouterLink :to="`/archives/${archive.id}/edit?v=${archive.rowVersion}`">编辑元数据</RouterLink></section><section class="panel"><h2>版本时间线</h2><ol><li v-for="v in archive.versions" :key="v.id">版本 {{v.versionNumber}} · {{v.filename}} · {{v.status}} · {{v.createdAt}} <button v-if="v.status==='PENDING_REVIEW'" @click="approve(v.id)">批准此版本</button></li></ol><p v-if="!archive.versions?.length">尚无文件版本</p><label>上传 DOCX、TXT 或 PDF<input type="file" accept=".docx,.txt,.pdf" @change="file=($event.target as HTMLInputElement).files?.[0]"></label><button @click="upload">上传版本</button><button @click="submit">提交审核</button></section></template></main></template>
<style scoped>.detail{max-width:900px;margin:2rem auto;padding:1rem;color:#203149}header{display:flex;justify-content:space-between;align-items:center;margin:1rem 0}header p{color:#8390a0}h1{font-size:1.5rem}.panel{margin:1rem 0;padding:1.3rem;background:white;border:1px solid #e5eaf0;border-radius:9px}.panel h2{font-size:1rem}label{display:block;margin:1rem 0}button{margin:.2rem;padding:.6rem .9rem;border:0;border-radius:5px;background:#245db2;color:#fff}li{padding:.5rem}</style>
