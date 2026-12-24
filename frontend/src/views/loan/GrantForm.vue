<script setup lang="ts">
import { ref } from 'vue'
import { loansApi } from '../../api/loans'
const props=defineProps<{loanId:number}>(), days=ref(7), comment=ref(''), error=ref(''), saved=ref(false)
async function grant(){const start=new Date(),end=new Date(start.getTime()+days.value*86400000);try{await loansApi.grant(props.loanId,start.toISOString(),end.toISOString(),comment.value);saved.value=true}catch{error.value='授权未完成，请刷新待办后重试。'}}
</script>
<template><form class="grant" @submit.prevent="grant"><label>授权天数<input v-model.number="days" type="number" min="1" max="365" required /></label><label>处理意见<textarea v-model="comment" maxlength="1000" /></label><button :disabled="saved">{{ saved?'已授权':'确认授权' }}</button><p v-if="error" role="alert">{{ error }}</p></form></template>
<style scoped>.grant{display:grid;gap:.8rem}label{display:grid;gap:.4rem;color:#53647b}input,textarea{padding:.6rem;border:1px solid #d8e0e9;border-radius:7px;font:inherit}textarea{min-height:60px}button{justify-self:start;padding:.55rem .9rem;color:white;background:#245db2;border:0;border-radius:7px}</style>
