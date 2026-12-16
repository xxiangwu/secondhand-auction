<template>
  <div class="user-shell">
    <header class="top-nav">
      <div class="nav-inner">
        <router-link to="/market" class="brand">
          <span class="brand-dot">拍</span>
          <span>拾光拍</span>
          <span class="brand-sub">C2C 用户端</span>
        </router-link>

        <nav class="nav-links">
          <router-link to="/market" active-class="active">逛市场</router-link>
          <router-link to="/sell" active-class="active">卖闲置 / OSS上传</router-link>
          <router-link to="/orders" active-class="active">我的订单</router-link>
          <router-link to="/wallet" active-class="active">我的钱包</router-link>
          <router-link to="/profile" active-class="active">个人中心</router-link>
        </nav>

        <div class="nav-right">
          <button
            class="health-pill"
            :class="healthOk ? 'ok' : 'down'"
            title="点击重新检测 /common/health"
            @click="pingHealth"
          >
            <span class="dot"></span>
            <span>{{ healthOk ? '8080 已连通' : '后端未启动' }}</span>
          </button>

          <template v-if="authState.userToken">
            <router-link to="/profile" class="user-chip">
              <span>{{ authState.userInfo?.nickname || authState.userInfo?.username || '已登录' }}</span>
            </router-link>
            <button class="btn btn-sm btn-ghost" @click="handleLogout">退出</button>
          </template>
          <template v-else>
            <router-link to="/login" class="btn btn-sm btn-primary">登录 / 注册</router-link>
          </template>

          <router-link to="/admin/dashboard" class="btn btn-sm btn-outline">管理后台 →</router-link>
        </div>
      </div>
    </header>

    <main class="container">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { checkHealth, userLogout } from '../../api/user'
import { authState, clearUserAuth, toast } from '../../utils/store'

const router = useRouter()
const healthOk = ref(false)

async function pingHealth() {
  try {
    const res = await checkHealth()
    healthOk.value = res?.status === 'UP'
  } catch {
    healthOk.value = false
  }
}

async function handleLogout() {
  try {
    await userLogout()
  } catch {
    // 即使后端尚未实现 logout，也清理前端登录态
  } finally {
    clearUserAuth()
    toast.info('已退出用户端登录')
    router.push('/login')
  }
}

onMounted(pingHealth)
</script>

<style scoped>
.top-nav {
  position: sticky;
  top: 0;
  z-index: 100;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--border);
}
.nav-inner {
  max-width: 1220px;
  margin: 0 auto;
  padding: 0 20px;
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 17px;
  font-weight: 700;
  color: var(--text);
}
.brand-dot {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: linear-gradient(135deg, #0f766e, #14b8a6);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
}
.brand-sub {
  font-size: 11px;
  font-weight: 500;
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--primary-soft);
  color: var(--primary);
}
.nav-links {
  display: flex;
  align-items: center;
  gap: 4px;
}
.nav-links a {
  padding: 7px 12px;
  border-radius: 8px;
  color: var(--text-secondary);
  font-weight: 500;
}
.nav-links a:hover {
  background: #f3f4f6;
  color: var(--text);
}
.nav-links a.active {
  background: var(--primary-soft);
  color: var(--primary);
}
.nav-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.health-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: #fff;
  font-size: 12px;
  cursor: pointer;
}
.health-pill .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.health-pill.ok .dot { background: #10b981; }
.health-pill.down .dot { background: #ef4444; }
.user-chip {
  padding: 4px 10px;
  border-radius: 999px;
  background: #f3f4f6;
  font-size: 13px;
  font-weight: 500;
}
</style>
