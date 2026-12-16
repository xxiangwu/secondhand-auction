<template>
  <div class="admin-shell">
    <aside class="admin-sidebar">
      <div class="sidebar-brand">
        <span class="badge-dot">管</span>
        <div>
          <div style="font-weight: 700; font-size: 15px;">拾光拍 · 管理端</div>
          <div style="font-size: 11px; color: #94a3b8;">ADMIN 平台管理后台</div>
        </div>
      </div>

      <nav class="sidebar-nav">
        <router-link to="/admin/dashboard" active-class="active">📊 工作台与审计日志</router-link>
        <router-link to="/admin/categories" active-class="active">🏷️ 商品分类管理</router-link>
        <router-link to="/admin/items" active-class="active">🔍 商品审核与监管</router-link>
        <router-link to="/admin/users" active-class="active">👥 账号与权限管理</router-link>
        <router-link to="/admin/orders" active-class="active">📑 全平台订单监管</router-link>
      </nav>

      <div class="sidebar-footer">
        <router-link to="/market" class="back-btn">← 返回 C 端用户市场</router-link>
      </div>
    </aside>

    <div class="admin-main">
      <header class="admin-topbar">
        <div style="display: flex; align-items: center; gap: 10px;">
          <strong style="font-size: 15px;">{{ $route.meta?.title || '平台管理后台' }}</strong>
        </div>

        <div style="display: flex; align-items: center; gap: 10px;">
          <template v-if="authState.adminToken">
            <span class="tag tag-warning">{{ authState.adminInfo?.role || 'ADMIN' }}</span>
            <span style="font-weight: 500;">
              {{ authState.adminInfo?.nickname || authState.adminInfo?.username || '后台账号' }}
            </span>
            <button class="btn btn-sm btn-outline" @click="handleLogout">退出后台</button>
          </template>
          <template v-else>
            <router-link to="/admin/login" class="btn btn-sm btn-primary">登录管理端</router-link>
          </template>
        </div>
      </header>

      <div class="admin-content">
        <div v-if="!authState.adminToken" class="warn-banner">
          当前尚未登录管理端账号（与 C 端用户登录态相互独立），请先
          <router-link to="/admin/login" style="text-decoration: underline; font-weight: 600;">登录管理员账号</router-link>
          后调用 <code>/admin/**</code> 接口。
        </div>
        <router-view />
      </div>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { adminLogout } from '../../api/admin'
import { authState, clearAdminAuth, toast } from '../../utils/store'

const router = useRouter()

async function handleLogout() {
  try {
    await adminLogout()
  } catch {
    // ignore if backend logout not yet implemented
  } finally {
    clearAdminAuth()
    toast.info('已退出管理端')
    router.push('/admin/login')
  }
}
</script>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
}
.admin-sidebar {
  width: 236px;
  background: var(--admin-bg);
  color: #e2e8f0;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}
.sidebar-brand {
  padding: 18px 18px;
  display: flex;
  align-items: center;
  gap: 10px;
  border-bottom: 1px solid #1e293b;
}
.badge-dot {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: #ea580c;
  color: #fff;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.sidebar-nav {
  padding: 14px 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
}
.sidebar-nav a {
  padding: 10px 12px;
  border-radius: 8px;
  color: #cbd5e1;
  font-size: 14px;
  font-weight: 500;
}
.sidebar-nav a:hover {
  background: var(--admin-hover);
  color: #fff;
}
.sidebar-nav a.active {
  background: #0f766e;
  color: #fff;
}
.sidebar-footer {
  padding: 14px;
  border-top: 1px solid #1e293b;
}
.back-btn {
  display: block;
  text-align: center;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid #334155;
  color: #cbd5e1;
  font-size: 13px;
}
.back-btn:hover {
  background: #1e293b;
  color: #fff;
}
.admin-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.admin-topbar {
  height: 60px;
  background: #fff;
  border-bottom: 1px solid var(--border);
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.admin-content {
  padding: 22px 24px 80px;
  max-width: 1280px;
  width: 100%;
}
</style>
