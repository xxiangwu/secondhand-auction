<template>
  <div class="admin-login-page">
    <div class="card login-box">
      <div style="text-align: center; margin-bottom: 20px;">
        <div class="login-logo">管</div>
        <h2 style="margin: 10px 0 4px;">拾光拍 · 平台管理端</h2>
        <div class="muted">仅允许 ADMIN（平台管理员）登录，统一负责审核与后台管理</div>
      </div>

      <div class="form-group">
        <label class="form-label">管理员账号</label>
        <input v-model.trim="form.username" class="input" placeholder="请输入管理员账号（默认 admin）" @keyup.enter="handleLogin" />
      </div>
      <div class="form-group">
        <label class="form-label">密码</label>
        <input v-model="form.password" type="password" class="input" placeholder="测试密码统一为 123456" @keyup.enter="handleLogin" />
      </div>

      <button class="btn btn-primary btn-lg" style="width: 100%; margin-top: 8px;" :disabled="loading" @click="handleLogin">
        {{ loading ? '登录中...' : '登录管理后台（POST /admin/auth/login）' }}
      </button>

      <div class="quick-fill">
        <div class="muted" style="margin-bottom: 6px;">一键填入默认管理员账号（密码 123456）：</div>
        <div style="display: flex; gap: 8px;">
          <button class="btn btn-sm btn-outline" @click="fill('admin')">admin（平台管理员）</button>
        </div>
      </div>

      <div style="margin-top: 16px; text-align: center;">
        <router-link to="/market" class="muted" style="text-decoration: underline;">← 返回 C 端用户市场</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { adminLogin } from '../../api/admin'
import { setAdminAuth, toast } from '../../utils/store'

const router = useRouter()
const loading = ref(false)
const form = reactive({ username: 'admin', password: '123456' })

function fill(u) {
  form.username = u
  form.password = '123456'
}

async function handleLogin() {
  if (!form.username || !form.password) {
    toast.warn('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const res = await adminLogin({ ...form })
    setAdminAuth(res.token, res)
    toast.success(`登录成功：${res.nickname || res.username}（${res.role}）`)
    router.push('/admin/dashboard')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.admin-login-page {
  min-height: 100vh;
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}
.login-box {
  width: 100%;
  max-width: 420px;
}
.login-logo {
  width: 44px;
  height: 44px;
  margin: 0 auto;
  border-radius: 12px;
  background: #ea580c;
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.quick-fill {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px dashed var(--border);
}
</style>
