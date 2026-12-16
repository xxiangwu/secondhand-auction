<template>
  <div class="card">
    <div class="card-header">
      <h3 class="card-title">平台账号与权限管理（/admin/user/** · ADMIN）</h3>
      <button class="btn btn-primary" @click="openAdminModal">+ 新增管理员</button>
    </div>

    <div class="toolbar">
      <input v-model.trim="query.username" class="input" placeholder="用户名 / 昵称搜索" @keyup.enter="search" />
      <select v-model="query.role" class="select" @change="search">
        <option value="">全部角色</option>
        <option value="USER">普通用户 (USER)</option>
        <option value="ADMIN">平台管理员 (ADMIN)</option>
      </select>
      <select v-model="query.status" class="select" @change="search">
        <option value="">全部状态</option>
        <option :value="1">正常 (1)</option>
        <option :value="0">禁用 (0)</option>
      </select>
      <button class="btn btn-primary" @click="search">查询</button>
    </div>

    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>用户名</th>
            <th>昵称</th>
            <th>手机号</th>
            <th>角色</th>
            <th>状态</th>
            <th>注册时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!rows.length">
            <td colspan="8" class="empty-box" style="padding: 28px;">暂无账号数据</td>
          </tr>
          <tr v-for="u in rows" :key="u.id">
            <td class="mono">#{{ u.id }}</td>
            <td class="mono">{{ u.username }}</td>
            <td>{{ u.nickname }}</td>
            <td class="mono">{{ u.phone || '-' }}</td>
            <td>
              <span :class="['tag', ROLE_MAP[u.role]?.cls || 'tag-gray']">
                {{ ROLE_MAP[u.role]?.label || u.role }}
              </span>
            </td>
            <td>
              <span :class="['tag', u.status === 1 ? 'tag-primary' : 'tag-danger']">
                {{ u.status === 1 ? '正常' : '已禁用' }}
              </span>
            </td>
            <td>{{ u.createTime }}</td>
            <td>
              <button
                class="btn btn-sm"
                :class="u.status === 1 ? 'btn-danger' : 'btn-primary'"
                @click="toggleStatus(u)"
              >
                {{ u.status === 1 ? '禁用账号' : '启用账号' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="total > 0" class="pagination">
      <span>共 {{ total }} 个账号</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="query.page--; loadUsers()">上一页</button>
      <span>第 {{ query.page }} 页</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page * query.pageSize >= total" @click="query.page++; loadUsers()">下一页</button>
    </div>

    <!-- 新增管理员弹窗 -->
    <div v-if="modal.open" class="modal-mask" @click.self="modal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>新增平台管理员（role=ADMIN）</h3>
          <button class="btn btn-sm btn-ghost" @click="modal.open = false">✕</button>
        </div>
        <div class="form-group">
          <label class="form-label">用户名 <span class="req">*</span></label>
          <input v-model.trim="modal.username" class="input" placeholder="如 admin02" />
        </div>
        <div class="form-group">
          <label class="form-label">初始密码（选填，默认 123456）</label>
          <input v-model="modal.password" type="password" class="input" placeholder="123456" />
        </div>
        <div class="form-group">
          <label class="form-label">姓名 / 昵称 <span class="req">*</span></label>
          <input v-model.trim="modal.nickname" class="input" placeholder="如：管理员小李" />
        </div>
        <div class="form-group">
          <label class="form-label">手机号 <span class="req">*</span></label>
          <input v-model.trim="modal.phone" class="input" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="modal.open = false">取消</button>
          <button class="btn btn-primary" @click="submitAdmin">创建管理员</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { createAdminAccount, pageAdminUsers, updateUserStatus } from '../../api/admin'
import { ROLE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

const rows = ref([])
const total = ref(0)
const query = reactive({ page: 1, pageSize: 10, username: '', role: '', status: '' })
const modal = reactive({ open: false, username: '', password: '', nickname: '', phone: '' })

async function loadUsers() {
  if (!authState.adminToken) return
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.username) params.username = query.username
    if (query.role) params.role = query.role
    if (query.status !== '') params.status = query.status
    const res = await pageAdminUsers(params)
    rows.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    rows.value = []
    total.value = 0
  }
}

function search() {
  query.page = 1
  loadUsers()
}

function openAdminModal() {
  Object.assign(modal, { open: true, username: '', password: '', nickname: '', phone: '' })
}

async function submitAdmin() {
  if (!modal.username || !modal.nickname || !modal.phone) {
    toast.warn('请填写管理员必填信息')
    return
  }
  await createAdminAccount({
    username: modal.username,
    password: modal.password || undefined,
    nickname: modal.nickname,
    phone: modal.phone
  })
  toast.success('新增管理员成功')
  modal.open = false
  loadUsers()
}

async function toggleStatus(u) {
  const next = u.status === 1 ? 0 : 1
  if (!confirm(`确认将账号「${u.username}」${next === 1 ? '启用' : '禁用'}吗？`)) return
  await updateUserStatus(next, u.id)
  toast.success('账号状态更新成功')
  loadUsers()
}

onMounted(loadUsers)
</script>
