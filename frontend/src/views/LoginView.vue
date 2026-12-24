<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { auth } from '../stores/auth'

const router = useRouter()
const username = ref('')
const password = ref('')
const pending = ref(false)
const error = ref('')
async function submit() {
  if (pending.value) return
  pending.value = true
  error.value = ''
  try { await auth.login(username.value, password.value); await router.replace('/') }
  catch { error.value = '登录失败，请检查账号和密码后重试。' }
  finally { pending.value = false }
}
</script>

<template>
  <main class="login-page">
    <section class="login-card" aria-labelledby="login-title">
      <div class="brand-mark" aria-hidden="true">档</div>
      <p class="eyebrow">数字档案管理平台</p>
      <h1 id="login-title">欢迎回来</h1>
      <p class="intro">登录以继续访问档案工作空间</p>
      <form @submit.prevent="submit">
        <label for="username">账号</label>
        <input id="username" v-model="username" name="username" autocomplete="username" required placeholder="请输入账号">
        <label for="password">密码</label>
        <input id="password" v-model="password" name="password" autocomplete="current-password" type="password" required placeholder="请输入密码">
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="pending">{{ pending ? '正在登录…' : '登录' }}</button>
      </form>
      <p class="demo-note">演示账号密码均为 password。部署前请修改演示账号密码。</p>
      <details class="demo-note"><summary>查看演示账号</summary><p>员工 demo.employee<br>部门负责人 demo.leader<br>档案管理员 demo.archive<br>系统管理员 demo.system</p></details>
    </section>
    <footer>安全、规范地管理机构数字档案</footer>
  </main>
</template>

<style scoped>
.login-page { min-height: 100vh; display: grid; place-content: center; gap: 2rem; padding: 2rem 1rem; background: #f2f5f9; color: #17283f; font-family: Inter, "Microsoft YaHei", sans-serif; }
.login-card { width: min(100%, 420px); box-sizing: border-box; padding: 2.5rem; background: white; border: 1px solid #e5eaf1; border-radius: 14px; box-shadow: 0 12px 36px #20334c0b; }
.brand-mark { display: grid; place-items: center; width: 42px; height: 42px; border-radius: 10px; color: white; background: #245db2; font-size: 1.2rem; font-weight: 700; }
.eyebrow { margin: 1.5rem 0 .4rem; color: #50709b; font-size: .82rem; font-weight: 600; letter-spacing: .04em; }
h1 { margin: 0; font-size: 1.8rem; letter-spacing: -.04em; }
.intro { margin: .55rem 0 1.7rem; color: #66778d; font-size: .94rem; }
form { display: grid; gap: .65rem; }
label { margin-top: .25rem; color: #34465d; font-size: .86rem; font-weight: 600; }
input { min-height: 44px; box-sizing: border-box; padding: .7rem .8rem; border: 1px solid #d8e0ea; border-radius: 7px; font: inherit; outline: none; }
input:focus { border-color: #3976cf; box-shadow: 0 0 0 3px #3976cf22; }
button { min-height: 46px; margin-top: .8rem; border: 0; border-radius: 7px; color: white; background: #245db2; font: inherit; font-weight: 600; cursor: pointer; }
button:hover { background: #194e9e; } button:disabled { cursor: wait; opacity: .72; }
.error { margin: .2rem 0 0; color: #b42318; font-size: .87rem; }
.demo-note { margin: 1.25rem 0 0; color: #78879a; font-size: .78rem; line-height: 1.55; }
footer { color: #8592a4; text-align: center; font-size: .8rem; }
@media (max-width: 480px) { .login-card { padding: 1.7rem; } }
</style>
