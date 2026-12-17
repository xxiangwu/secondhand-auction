<template>
  <div class="card">
    <div class="card-header">
      <h3 class="card-title">商品审核与违规监管（/admin/item/** · ADMIN）</h3>
      <button class="btn btn-sm btn-outline" @click="loadItems">刷新列表</button>
    </div>

    <div class="toolbar">
      <select v-model="query.status" class="select" @change="search">
        <option value="">全部状态</option>
        <option value="PENDING_AUDIT">待审核 (PENDING_AUDIT)</option>
        <option value="ON_SALE">一口价在售 (ON_SALE)</option>
        <option value="AUCTIONING">竞拍中 (AUCTIONING)</option>
        <option value="SOLD">已售出 (SOLD)</option>
        <option value="UNSOLD">流拍 (UNSOLD)</option>
        <option value="REJECTED">已驳回 (REJECTED)</option>
        <option value="CLOSED">已关闭/下架 (CLOSED)</option>
      </select>
      <select v-model="query.saleMode" class="select" @change="search">
        <option value="">全部模式</option>
        <option :value="1">一口价直卖</option>
        <option :value="2">限时竞价</option>
      </select>
      <select v-model="query.categoryId" class="select" @change="search">
        <option value="">全部分类</option>
        <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select>
      <input v-model.trim="query.keyword" class="input" placeholder="标题关键词" @keyup.enter="search" />
      <input v-model.trim="query.sellerId" class="input" style="width: 110px; min-width: 110px;" placeholder="卖家ID" @keyup.enter="search" />
      <button class="btn btn-primary" @click="search">筛选</button>
      <button class="btn btn-outline" @click="reset">重置</button>
    </div>

    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>商品标题 / 卖家</th>
            <th>分类 / 模式</th>
            <th>定价 / 结拍时间</th>
            <th>状态</th>
            <th>审核备注</th>
            <th>发布时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!rows.length">
            <td colspan="8" class="empty-box" style="padding: 28px;">暂无商品数据</td>
          </tr>
          <tr v-for="it in rows" :key="it.id">
            <td class="mono">#{{ it.id }}</td>
            <td>
              <div style="font-weight: 500;">{{ it.title }}</div>
              <div class="muted">卖家：{{ it.sellerNickname || `#${it.sellerId}` }}</div>
            </td>
            <td>
              <div>{{ it.categoryName || `分类#${it.categoryId}` }}</div>
              <span :class="['tag', SALE_MODE_MAP[it.saleMode]?.cls || 'tag-gray']">
                {{ SALE_MODE_MAP[it.saleMode]?.label }}
              </span>
            </td>
            <td class="mono" style="font-size: 12px;">
              <div v-if="it.saleMode === 1">一口价 ¥{{ formatMoney(it.fixedPrice) }} / 库存 {{ it.stock }}</div>
              <template v-else>
                <div>起拍 ¥{{ formatMoney(it.startPrice) }} / 保证金 ¥{{ formatMoney(it.depositAmount) }}</div>
                <div class="muted">
                  {{ it.auctionEndTime ? `结拍：${it.auctionEndTime}` : `时长：${formatDuration(it.auctionDurationMinutes)}（通过后开始计时）` }}
                </div>
              </template>
            </td>
            <td>
              <span :class="['tag', ITEM_STATUS_MAP[it.status]?.cls || 'tag-gray']">
                {{ ITEM_STATUS_MAP[it.status]?.label || it.status }}
              </span>
            </td>
            <td class="muted">{{ it.auditRemark || '-' }}</td>
            <td>{{ it.createTime }}</td>
            <td>
              <div style="display: flex; gap: 6px; flex-wrap: wrap;">
                <button class="btn btn-sm btn-outline" @click="openDetail(it.id)">详情</button>
                <button
                  v-if="it.status === 'PENDING_AUDIT'"
                  class="btn btn-sm btn-primary"
                  @click="openAudit(it, true)"
                >通过</button>
                <button
                  v-if="it.status === 'PENDING_AUDIT'"
                  class="btn btn-sm btn-danger"
                  @click="openAudit(it, false)"
                >驳回</button>
                <button
                  v-if="it.status === 'ON_SALE' || it.status === 'AUCTIONING'"
                  class="btn btn-sm btn-danger"
                  @click="openForceClose(it)"
                >强下架</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="total > 0" class="pagination">
      <span>共 {{ total }} 条</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="query.page--; loadItems()">上一页</button>
      <span>第 {{ query.page }} 页</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page * query.pageSize >= total" @click="query.page++; loadItems()">下一页</button>
    </div>

    <!-- 审核弹窗 -->
    <div v-if="auditModal.open" class="modal-mask" @click.self="auditModal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>{{ auditModal.approved ? '审核通过商品' : '驳回商品' }} #{{ auditModal.id }}</h3>
          <button class="btn btn-sm btn-ghost" @click="auditModal.open = false">✕</button>
        </div>
        <p style="margin: 0 0 12px;">商品：<strong>{{ auditModal.title }}</strong></p>
        <div class="form-group">
          <label class="form-label">审核意见 {{ auditModal.approved ? '（选填）' : '（必填原因）' }}</label>
          <textarea v-model.trim="auditModal.remark" class="textarea" placeholder="请输入审核备注或驳回原因..." />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="auditModal.open = false">取消</button>
          <button :class="['btn', auditModal.approved ? 'btn-primary' : 'btn-danger']" @click="submitAudit">
            {{ auditModal.approved ? '确认通过并上架' : '确认驳回' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 强制下架弹窗 -->
    <div v-if="closeModal.open" class="modal-mask" @click.self="closeModal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>强制下架违规商品 #{{ closeModal.id }}</h3>
          <button class="btn btn-sm btn-ghost" @click="closeModal.open = false">✕</button>
        </div>
        <div class="form-group">
          <label class="form-label">下架原因 <span class="req">*</span></label>
          <input v-model.trim="closeModal.reason" class="input" placeholder="如：涉嫌违禁品/虚假描述" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="closeModal.open = false">取消</button>
          <button class="btn btn-danger" @click="submitForceClose">确认强下架</button>
        </div>
      </div>
    </div>

    <!-- 审核详情弹窗 -->
    <div v-if="detailItem" class="modal-mask" @click.self="detailItem = null">
      <div class="modal-box">
        <div class="modal-header">
          <h3>商品审核详情 #{{ detailItem.id }}</h3>
          <button class="btn btn-sm btn-ghost" @click="detailItem = null">✕</button>
        </div>
        <img
          v-if="detailItem.coverImageUrl"
          :src="detailItem.coverImageUrl"
          style="width: 100%; max-height: 220px; object-fit: cover; border-radius: 8px; margin-bottom: 12px;"
        />
        <div style="display: flex; flex-direction: column; gap: 6px; font-size: 13px;">
          <div><strong>标题：</strong>{{ detailItem.title }}</div>
          <div><strong>分类：</strong>{{ detailItem.categoryName || `#${detailItem.categoryId}` }}</div>
          <div><strong>卖家：</strong>{{ detailItem.sellerNickname || `#${detailItem.sellerId}` }}</div>
          <div><strong>状态：</strong>{{ detailItem.status }}</div>
          <div><strong>描述：</strong>{{ detailItem.description || '无' }}</div>
          <div><strong>审核备注：</strong>{{ detailItem.auditRemark || '无' }}</div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-primary" @click="detailItem = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  auditAdminItem,
  forceCloseAdminItem,
  getAdminItemDetail,
  listAdminCategories,
  pageAdminItems
} from '../../api/admin'
import { formatDuration, formatMoney, ITEM_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

const rows = ref([])
const total = ref(0)
const categories = ref([])
const detailItem = ref(null)

const query = reactive({
  page: 1,
  pageSize: 10,
  status: '',
  saleMode: '',
  categoryId: '',
  keyword: '',
  sellerId: ''
})

const auditModal = reactive({ open: false, id: null, title: '', approved: true, remark: '' })
const closeModal = reactive({ open: false, id: null, reason: '' })

async function loadCategories() {
  if (!authState.adminToken) return
  try {
    const res = await listAdminCategories()
    categories.value = Array.isArray(res) ? res : []
  } catch {
    categories.value = []
  }
}

async function loadItems() {
  if (!authState.adminToken) return
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.status) params.status = query.status
    if (query.saleMode !== '') params.saleMode = query.saleMode
    if (query.categoryId !== '') params.categoryId = query.categoryId
    if (query.keyword) params.keyword = query.keyword
    if (query.sellerId) params.sellerId = Number(query.sellerId)
    const res = await pageAdminItems(params)
    rows.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    rows.value = []
    total.value = 0
  }
}

function search() {
  query.page = 1
  loadItems()
}

function reset() {
  Object.assign(query, { page: 1, status: '', saleMode: '', categoryId: '', keyword: '', sellerId: '' })
  loadItems()
}

function openAudit(it, approved) {
  Object.assign(auditModal, {
    open: true,
    id: it.id,
    title: it.title,
    approved,
    remark: approved ? '审核通过' : ''
  })
}

async function submitAudit() {
  if (!auditModal.approved && !auditModal.remark) {
    toast.warn('驳回商品时请填写原因')
    return
  }
  await auditAdminItem(auditModal.id, { approved: auditModal.approved, auditRemark: auditModal.remark })
  toast.success(auditModal.approved ? '已审核通过并上架！' : '已驳回该商品')
  auditModal.open = false
  loadItems()
}

function openForceClose(it) {
  Object.assign(closeModal, { open: true, id: it.id, reason: '' })
}

async function submitForceClose() {
  if (!closeModal.reason) {
    toast.warn('请填写强制下架原因')
    return
  }
  await forceCloseAdminItem(closeModal.id, closeModal.reason)
  toast.success('商品已强制下架')
  closeModal.open = false
  loadItems()
}

async function openDetail(id) {
  detailItem.value = await getAdminItemDetail(id)
}

onMounted(() => {
  loadCategories()
  loadItems()
})
</script>
