<template>
  <div class="auth-wrap">
    <div class="card auth-card">
      <div class="tabs" style="margin-bottom: 18px;">
        <button :class="['tab-btn', mode === 'login' ? 'active' : '']" @click="mode = 'login'">用户登录</button>
        <button :class="['tab-btn', mode === 'register' ? 'active' : '']" @click="mode = 'register'">注册新账号</button>
      </div>

      <template v-if="mode === 'login'">
        <div class="form-group">
          <label class="form-label">用户名</label>
          <input v-model.trim="loginForm.username" class="input" placeholder="如 buyer01 / seller01" @keyup.enter="handleLogin" />
        </div>
        <div class="form-group">
          <label class="form-label">密码</label>
          <input v-model="loginForm.password" type="password" class="input" placeholder="测试账号统一密码 123456" @keyup.enter="handleLogin" />
        </div>
        <button class="btn btn-primary btn-lg" style="width: 100%; margin-top: 6px;" :disabled="loading" @click="handleLogin">
          {{ loading ? '登录中...' : '登录 C2C 用户端' }}
        </button>

        <div class="quick-accounts">
          <div class="muted" style="margin-bottom: 6px;">一键填入测试账号（密码均为 123456）：</div>
          <div style="display: flex; gap: 6px; flex-wrap: wrap;">
            <button class="btn btn-sm btn-outline" @click="fill('seller01')">seller01 (卖家小陈)</button>
            <button class="btn btn-sm btn-outline" @click="fill('buyer01')">buyer01 (买家小林)</button>
            <button class="btn btn-sm btn-outline" @click="fill('buyer02')">buyer02 (竞拍小周)</button>
          </div>
        </div>
      </template>

      <template v-else>
        <div class="form-group">
          <label class="form-label">用户名 <span class="req">*</span></label>
          <input v-model.trim="regForm.username" class="input" placeholder="4-32位唯一用户名" />
        </div>
        <div class="form-group">
          <label class="form-label">密码 <span class="req">*</span></label>
          <input v-model="regForm.password" type="password" class="input" placeholder="6-32位密码" />
        </div>
        <div class="form-group">
          <label class="form-label">昵称 <span class="req">*</span></label>
          <input v-model.trim="regForm.nickname" class="input" placeholder="显示给买卖双方的昵称" />
        </div>
        <div class="form-group">
          <label class="form-label">手机号 <span class="req">*</span></label>
          <input v-model.trim="regForm.phone" class="input" placeholder="唯一手机号" />
        </div>
        <button class="btn btn-primary btn-lg" style="width: 100%; margin-top: 6px;" :disabled="loading" @click="handleRegister">
          {{ loading ? '提交中...' : '注册并自动开通模拟钱包' }}
        </button>
      </template>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { userLogin, userRegister } from '../../api/user'
import { setUserAuth, toast } from '../../utils/store'

const router = useRouter()
const mode = ref('login')
const loading = ref(false)

const loginForm = reactive({ username: 'buyer01', password: '123456' })
const regForm = reactive({ username: '', password: '', nickname: '', phone: '' })

function fill(username) {
  loginForm.username = username
  loginForm.password = '123456'
}

async function handleLogin() {
  if (!loginForm.username || !loginForm.password) {
    toast.warn('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const res = await userLogin({ ...loginForm })
    setUserAuth(res.token, res)
    toast.success(`欢迎回来，${res.nickname || res.username}！`)
    router.push('/market')
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (!regForm.username || !regForm.password || !regForm.nickname || !regForm.phone) {
    toast.warn('请完整填写注册信息')
    return
  }
  loading.value = true
  try {
    await userRegister({ ...regForm })
    toast.success('注册成功！请使用新账号登录')
    loginForm.username = regForm.username
    loginForm.password = regForm.password
    mode.value = 'login'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-wrap {
  display: flex;
  justify-content: center;
  padding-top: 32px;
}
.auth-card {
  width: 100%;
  max-width: 440px;
}
.quick-accounts {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed var(--border);
}
</style>
