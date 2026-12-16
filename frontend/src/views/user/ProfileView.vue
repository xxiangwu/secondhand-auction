<template>
  <div>
    <div v-if="!authState.userToken" class="warn-banner">
      请先 <router-link to="/login" style="text-decoration: underline; font-weight: 600;">登录普通用户账号</router-link> 管理个人资料。
    </div>

    <div class="profile-grid">
      <div class="card">
        <div class="card-header">
          <h3 class="card-title">个人资料（GET / PUT /user/user/profile）</h3>
          <button class="btn btn-sm btn-outline" @click="loadProfile">刷新资料</button>
        </div>

        <div class="avatar-row">
          <div class="avatar-circle">
            <img v-if="profileForm.avatarUrl" :src="profileForm.avatarUrl" alt="头像" />
            <span v-else>{{ (profileForm.nickname || profileForm.username || 'U').slice(0, 1) }}</span>
          </div>
          <div>
            <input type="file" accept="image/*" @change="handleAvatarUpload" />
            <div class="muted" style="margin-top: 4px;">调用 POST /user/common/upload 上传头像到阿里云 OSS</div>
          </div>
        </div>

        <div class="form-group">
          <label class="form-label">用户名（只读）</label>
          <input :value="profileForm.username" class="input" disabled />
        </div>
        <div class="form-group">
          <label class="form-label">昵称</label>
          <input v-model.trim="profileForm.nickname" class="input" />
        </div>
        <div class="form-group">
          <label class="form-label">手机号</label>
          <input v-model.trim="profileForm.phone" class="input" />
        </div>
        <div class="form-group">
          <label class="form-label">头像 URL</label>
          <input v-model.trim="profileForm.avatarUrl" class="input" />
        </div>
        <button class="btn btn-primary" @click="handleSaveProfile">保存资料</button>
      </div>

      <div class="card">
        <div class="card-header">
          <h3 class="card-title">修改密码（PUT /user/user/password）</h3>
        </div>
        <div class="form-group">
          <label class="form-label">原密码</label>
          <input v-model="pwdForm.oldPassword" type="password" class="input" />
        </div>
        <div class="form-group">
          <label class="form-label">新密码</label>
          <input v-model="pwdForm.newPassword" type="password" class="input" />
        </div>
        <button class="btn btn-outline" @click="handleUpdatePwd">更新密码</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { getUserProfile, updateUserPassword, updateUserProfile, uploadImage } from '../../api/user'
import { authState, setUserAuth, toast } from '../../utils/store'

const profileForm = reactive({
  id: null,
  username: '',
  nickname: '',
  phone: '',
  avatarUrl: ''
})

const pwdForm = reactive({ oldPassword: '', newPassword: '' })

async function loadProfile() {
  if (!authState.userToken) return
  try {
    const data = await getUserProfile()
    if (data) Object.assign(profileForm, data)
  } catch {
    if (authState.userInfo) Object.assign(profileForm, authState.userInfo)
  }
}

async function handleAvatarUpload(e) {
  const file = e.target.files?.[0]
  if (!file) return
  try {
    const url = await uploadImage(file)
    profileForm.avatarUrl = url
    toast.success('头像已上传至阿里云 OSS，请点击“保存资料”生效')
  } finally {
    e.target.value = ''
  }
}

async function handleSaveProfile() {
  await updateUserProfile({
    nickname: profileForm.nickname,
    phone: profileForm.phone,
    avatarUrl: profileForm.avatarUrl
  })
  setUserAuth(authState.userToken, { ...(authState.userInfo || {}), ...profileForm })
  toast.success('个人资料保存成功')
}

async function handleUpdatePwd() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    toast.warn('请输入原密码和新密码')
    return
  }
  await updateUserPassword({ ...pwdForm })
  toast.success('密码修改成功')
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
}

onMounted(loadProfile)
</script>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 18px;
}
@media (max-width: 820px) {
  .profile-grid { grid-template-columns: 1fr; }
}
.avatar-row {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}
.avatar-circle {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: var(--primary-soft);
  color: var(--primary);
  font-size: 24px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  flex-shrink: 0;
}
.avatar-circle img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
</style>
