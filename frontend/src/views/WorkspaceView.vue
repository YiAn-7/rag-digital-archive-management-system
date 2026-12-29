<script setup lang="ts">
import { useRouter } from 'vue-router'
import { auth } from '../stores/auth'
const router = useRouter()
function signOut() { auth.logout(); void router.replace('/login') }
</script>
<template>
  <main class="workspace">
    <aside><div class="brand"><span>档</span>数字档案</div><p class="nav-label">工作空间</p><a class="active" href="/">总览</a><a href="/archives">档案目录</a><a href="/loans">我的借阅</a><a href="/rag">智能问答</a><a v-if="auth.user.value?.roles.includes('DEPARTMENT_LEADER')" href="/approvals/leader">负责人审批</a><a v-if="auth.user.value?.roles.some((role)=>['ARCHIVE_ADMIN','SYSTEM_ADMIN'].includes(role))" href="/approvals/archive">授权待办</a><a href="/admin">系统管理</a></aside>
    <section class="content"><header><div><p>工作空间 / 总览</p><h1>档案工作台</h1></div><div class="account"><span>{{ auth.user.value?.name }}</span><button @click="signOut">退出登录</button></div></header>
      <section class="welcome"><p>账号已验证</p><h2>{{ auth.user.value?.name }}</h2><p>当前角色：{{ auth.user.value?.roles.join('、') }}</p></section>
      <section v-if="router.currentRoute.value.path === '/forbidden'" class="notice" role="alert">当前账号没有访问此页面的权限。</section>
      <section class="empty"><h2>档案工作空间</h2><p>登录身份与角色权限已就绪。</p><nav v-if="auth.user.value?.roles.some((role)=>['SYSTEM_ADMIN','ARCHIVE_ADMIN'].includes(role))"><RouterLink to="/admin">运行概览</RouterLink><RouterLink to="/admin/users">用户管理</RouterLink><RouterLink to="/admin/roles">角色配置</RouterLink><RouterLink to="/admin/audit">审计</RouterLink><RouterLink to="/admin/operations">索引与盘点</RouterLink></nav></section>
    </section>
  </main>
</template>
<style scoped>
.workspace { min-height: 100vh; display: grid; grid-template-columns: 240px 1fr; color: #203149; background: #f4f6f9; font-family: Inter, "Microsoft YaHei", sans-serif; }
aside { padding: 1.5rem 1rem; background: #fff; border-right: 1px solid #e5eaf0; }.brand { display: flex; align-items: center; gap: .7rem; padding: .2rem .6rem 2.4rem; font-weight: 700; }.brand span { display: grid; place-items: center; width: 34px; height: 34px; color: white; background: #245db2; border-radius: 8px; }.nav-label { padding: 0 .6rem; color: #8995a5; font-size: .78rem; }aside a { display: block; margin: .25rem 0; padding: .7rem .8rem; color: #526277; border-radius: 7px; text-decoration: none; font-size: .9rem; }.active { color: #245db2; background: #edf3fc; font-weight: 600; }
.content { padding: 2rem clamp(1rem, 4vw, 3.5rem); }header { display: flex; align-items: center; justify-content: space-between; gap: 1rem; padding-bottom: 1.4rem; border-bottom: 1px solid #e2e7ee; }header p { margin: 0 0 .4rem; color: #8390a0; font-size: .8rem; }h1 { margin: 0; font-size: 1.45rem; }.account { display: flex; align-items: center; gap: 1rem; color: #53647b; font-size: .88rem; }.account button { border: 0; color: #245db2; background: transparent; cursor: pointer; }
.welcome,.empty,.notice { margin-top: 1.5rem; padding: 1.4rem 1.6rem; background: white; border: 1px solid #e5eaf0; border-radius: 10px; }.welcome p { margin: 0; color: #718096; font-size: .88rem; }.welcome h2 { margin: .4rem 0; font-size: 1.1rem; }.empty { margin-top: 1rem; }.empty h2 { margin: 0; font-size: 1rem; }.empty p { margin-bottom: 0; color: #718096; font-size: .88rem; }.empty nav{display:flex;flex-wrap:wrap;gap:.7rem;margin-top:1rem}.empty nav a{padding:.55rem .75rem;border-radius:7px;color:#245db2;background:#edf3fc;text-decoration:none;font-size:.85rem}.notice { color: #9b3128; }
@media (max-width: 640px) { .workspace { grid-template-columns: 1fr; } aside { padding: .8rem 1rem; border-right: 0; border-bottom: 1px solid #e5eaf0; }.brand { padding-bottom: .6rem; } .nav-label { display: none; } aside a { display: inline-block; } .content { padding-top: 1.2rem; } header { align-items: flex-start; flex-direction: column; } }
</style>
