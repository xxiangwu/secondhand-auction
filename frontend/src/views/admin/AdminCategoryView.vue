<template>
  <div class="card">
    <div class="card-header">
      <h3 class="card-title">商品分类管理（/admin/category/**）</h3>
      <button class="btn btn-primary" @click="openCreate">+ 新增分类</button>
    </div>

    <div class="toolbar">
      <input v-model.trim="query.name" class="input" placeholder="分类名称模糊搜索" @keyup.enter="search" />
      <select v-model="query.status" class="select" @change="search">
        <option value="">全部状态</option>
        <option :value="1">启用 (1)</option>
        <option :value="0">禁用 (0)</option>
      </select>
      <button class="btn btn-primary" @click="search">查询</button>
      <button class="btn btn-outline" @click="reset">重置</button>
    </div>

    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>分类名称</th>
            <th>状态</th>
            <th>创建时间</th>
            <th>更新时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!rows.length">
            <td colspan="5" class="empty-box" style="padding: 28px;">暂无分类数据</td>
          </tr>
          <tr v-for="c in rows" :key="c.id">
            <td style="font-weight: 500;">{{ c.name }}</td>
            <td>
              <span :class="['tag', c.status === 1 ? 'tag-primary' : 'tag-gray']">
                {{ c.status === 1 ? '启用' : '禁用' }}
              </span>
            </td>
            <td>{{ c.createTime }}</td>
            <td>{{ c.updateTime }}</td>
            <td>
              <div style="display: flex; gap: 6px;">
                <button class="btn btn-sm btn-outline" @click="openEdit(c)">编辑</button>
                <button class="btn btn-sm btn-outline" @click="toggleStatus(c)">
                  {{ c.status === 1 ? '禁用' : '启用' }}
                </button>
                <button class="btn btn-sm btn-danger" @click="handleDelete(c)">删除</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="total > 0" class="pagination">
      <span>共 {{ total }} 条</span>
      <select v-model.number="query.pageSize" class="select" @change="search">
        <option :value="5">5 条/页</option>
        <option :value="10">10 条/页</option>
        <option :value="20">20 条/页</option>
        <option :value="50">50 条/页</option>
      </select>
      <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="query.page--; loadList()">上一页</button>
      <span>第 {{ query.page }} / {{ Math.ceil(total / query.pageSize) }} 页</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page * query.pageSize >= total" @click="query.page++; loadList()">下一页</button>
    </div>

    <!-- 新增/编辑分类弹窗 -->
    <div v-if="modal.open" class="modal-mask" @click.self="modal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>{{ modal.id ? `编辑分类 #${modal.id}` : '新增商品分类' }}</h3>
          <button class="btn btn-sm btn-ghost" @click="modal.open = false">✕</button>
        </div>
        <div class="form-group">
          <label class="form-label">分类名称 <span class="req">*</span></label>
          <input v-model.trim="modal.name" class="input" placeholder="如：数码相机 / 乐器音响" />
        </div>
        <div class="form-group">
          <label class="form-label">排序值（数字越小越靠前） <span class="req">*</span></label>
          <input v-model.number="modal.sort" type="number" class="input" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="modal.open = false">取消</button>
          <button class="btn btn-primary" @click="handleSave">保存</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { createCategory, deleteCategory, pageCategories, updateCategory, updateCategoryStatus } from '../../api/admin'
import { authState, toast } from '../../utils/store'

const rows = ref([])
const total = ref(0)
const query = reactive({ page: 1, pageSize: 10, name: '', status: '' })
const modal = reactive({ open: false, id: null, name: '', sort: 10 })

async function loadList() {
  if (!authState.adminToken) return
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.name) params.name = query.name
    if (query.status !== '') params.status = query.status
    const res = await pageCategories(params)
    rows.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    rows.value = []
    total.value = 0
  }
}

function search() {
  query.page = 1
  loadList()
}

function reset() {
  query.name = ''
  query.status = ''
  query.page = 1
  loadList()
}

function openCreate() {
  Object.assign(modal, { open: true, id: null, name: '', sort: 10 })
}

function openEdit(c) {
  Object.assign(modal, { open: true, id: c.id, name: c.name, sort: c.sort })
}

async function handleSave() {
  if (!modal.name) {
    toast.warn('请输入分类名称')
    return
  }
  if (modal.id) {
    await updateCategory({ id: modal.id, name: modal.name, sort: modal.sort })
    toast.success('分类修改成功')
  } else {
    await createCategory({ name: modal.name, sort: modal.sort })
    toast.success('分类新增成功')
  }
  modal.open = false
  loadList()
}

async function toggleStatus(c) {
  const next = c.status === 1 ? 0 : 1
  await updateCategoryStatus(next, c.id)
  toast.success(`已${next === 1 ? '启用' : '禁用'}分类「${c.name}」`)
  loadList()
}

async function handleDelete(c) {
  if (!confirm(`确认删除分类「${c.name}」吗？（若分类下仍有关联商品后端会拒绝删除）`)) return
  await deleteCategory(c.id)
  toast.success('分类已删除')
  loadList()
}

onMounted(loadList)
</script>
