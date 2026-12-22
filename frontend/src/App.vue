<script setup lang="ts">
import { onMounted, ref } from 'vue'
import axios from 'axios'

const health = ref('检查中')

onMounted(async () => {
  try {
    const response = await axios.get('/api/v1/health')
    health.value = response.data.status
  } catch {
    health.value = '不可用'
  }
})
</script>

<template>
  <main class="page">
    <h1>数字档案 RAG 系统</h1>
    <p>API 健康状态：<strong>{{ health }}</strong></p>
  </main>
</template>

<style scoped>
.page { max-width: 960px; margin: 4rem auto; padding: 0 1.5rem; color: #243044; font-family: Arial, sans-serif; }
</style>
