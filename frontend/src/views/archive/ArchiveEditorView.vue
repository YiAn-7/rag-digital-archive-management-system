<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { archivesApi } from '../../api/archives'
const route=useRoute(), router=useRouter(), error=ref(''), busy=ref(false), rowVersion=ref(0)
const form=reactive({title:'',description:'',category:''})
onMounted(async()=>{if(route.params.id){const a=await archivesApi.detail(Number(route.params.id));rowVersion.value=a.rowVersion;Object.assign(form,{title:a.title,description:a.description||'',category:a.category||''})}})
async function save(){busy.value=true;error.value='';try{if(route.params.id) await archivesApi.update({...form,id:Number(route.params.id),status:'',currentVersionId:null,rowVersion:rowVersion.value});else await archivesApi.create(form);await router.push('/archives')}catch{error.value='保存失败，请检查输入或稍后重试'}finally{busy.value=false}}
</script>
<template><main class="editor"><RouterLink to="/archives">← 返回目录</RouterLink><h1>{{route.params.id?'编辑档案':'新建档案'}}</h1><form @submit.prevent="save"><label>档案名称<input v-model.trim="form.title" required maxlength="200"></label><label>分类<input v-model.trim="form.category" maxlength="100"></label><label>摘要<textarea v-model="form.description" maxlength="4000" rows="5"></textarea></label><p v-if="error" role="alert">{{error}}</p><button :disabled="busy">保存草稿</button></form></main></template>
<style scoped>.editor{max-width:720px;margin:2rem auto;padding:1.5rem;background:#fff;border:1px solid #e5eaf0;border-radius:10px;color:#203149}form,label{display:grid;gap:.5rem}form{gap:1.2rem}input,textarea{padding:.7rem;border:1px solid #ccd5e1;border-radius:6px;font:inherit}button{justify-self:start;padding:.7rem 1.2rem;border:0;border-radius:6px;background:#245db2;color:#fff}</style>
