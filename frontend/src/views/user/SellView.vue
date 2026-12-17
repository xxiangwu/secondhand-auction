<template>
  <div>
    <div v-if="!authState.userToken" class="warn-banner">
      当前未登录用户端账号，发布商品、上传 OSS 图片和查看「我发布的」需要先
      <router-link to="/login" style="text-decoration: underline; font-weight: 600;">登录普通用户账号</router-link>
      （注：如果你在 WebMvcConfig 临时放行了 <code>/user/common/upload</code>，下方图片上传可直接联调）。
    </div>

    <div class="tabs">
      <button :class="['tab-btn', activeTab === 'publish' ? 'active' : '']" @click="activeTab = 'publish'">
        {{ form.id ? `编辑商品 #${form.id}` : '发布闲置 / 竞拍商品' }}
      </button>
      <button :class="['tab-btn', activeTab === 'mine' ? 'active' : '']" @click="switchToMine">
        我发布的商品（卖家管理）
      </button>
    </div>

    <!-- Tab 1: 发布 / 编辑表单（含 OSS 上传联调） -->
    <div v-if="activeTab === 'publish'" class="card">
      <div class="card-header">
        <h3 class="card-title">
          {{ form.id ? `编辑商品 #${form.id}（修改后将重新进入待审核）` : '发布新商品（POST /user/item）' }}
        </h3>
        <button v-if="form.id" class="btn btn-sm btn-outline" @click="resetForm">取消编辑，切回新发布</button>
      </div>

      <!-- 阿里云 OSS 上传区 -->
      <div class="upload-card">
        <div class="upload-preview">
          <img v-if="form.coverImageUrl" :src="form.coverImageUrl" alt="预览图" />
          <span v-else class="muted">图片预览</span>
        </div>
        <div style="flex: 1;">
          <div style="font-weight: 600; margin-bottom: 6px;">封面图 · 阿里云 OSS 上传（POST /user/common/upload）</div>
          <div style="display: flex; gap: 10px; align-items: center; flex-wrap: wrap;">
            <input type="file" accept="image/*" @change="handleFileChange" />
            <span v-if="uploading" class="tag tag-info">正在上传至阿里云 OSS ...</span>
          </div>
          <input
            v-model.trim="form.coverImageUrl"
            class="input"
            style="margin-top: 8px;"
            placeholder="上传成功后自动回填 OSS 公网 URL，也可手动粘贴图片地址"
          />
        </div>
      </div>

      <div class="form-grid" style="margin-top: 16px;">
        <div class="form-group full">
          <label class="form-label">商品标题 <span class="req">*</span></label>
          <input v-model.trim="form.title" class="input" placeholder="如：九九新 Sony A7C2 微单机身 快门1800次" />
        </div>

        <div class="form-group">
          <label class="form-label">商品分类 <span class="req">*</span></label>
          <div style="display: flex; gap: 8px;">
            <select v-model="form.categoryId" class="select">
              <option value="">请选择分类</option>
              <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
            <input
              v-if="!categories.length"
              v-model.number="form.categoryId"
              type="number"
              class="input"
              style="width: 120px;"
              placeholder="手填分类ID"
            />
          </div>
        </div>

        <div class="form-group">
          <label class="form-label">交易模式 <span class="req">*</span></label>
          <select v-model.number="form.saleMode" class="select" :disabled="Boolean(form.id)">
            <option :value="1">1 - 一口价直卖</option>
            <option :value="2">2 - 限时竞价拍卖</option>
          </select>
        </div>

        <!-- 一口价字段 -->
        <template v-if="form.saleMode === 1">
          <div class="form-group">
            <label class="form-label">一口价（元） <span class="req">*</span></label>
            <input v-model.number="form.fixedPrice" type="number" step="0.01" class="input" placeholder="如 1999.00" />
          </div>
          <div class="form-group">
            <label class="form-label">库存数量 <span class="req">*</span></label>
            <input v-model.number="form.stock" type="number" min="1" class="input" />
          </div>
        </template>

        <!-- 限时竞价字段 -->
        <template v-else>
          <div class="form-group">
            <label class="form-label">起拍价（元） <span class="req">*</span></label>
            <input v-model.number="form.startPrice" type="number" step="0.01" class="input" placeholder="如 1200.00" />
          </div>
          <div class="form-group">
            <label class="form-label">最小加价幅度（元） <span class="req">*</span></label>
            <input v-model.number="form.bidIncrement" type="number" step="0.01" class="input" placeholder="如 50.00" />
          </div>
          <div class="form-group">
            <label class="form-label">参拍保证金（元，不能大于起拍价） <span class="req">*</span></label>
            <input v-model.number="form.depositAmount" type="number" step="0.01" class="input" placeholder="如 200.00" />
          </div>
          <div class="form-group">
            <label class="form-label">竞拍时长 <span class="req">*</span></label>
            <select v-model.number="form.auctionDurationMinutes" class="select">
              <option v-for="opt in durationOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <div class="muted" style="margin-top: 4px;">审核通过后才开始计时：结拍时间 = 审核通过时间 + 竞拍时长</div>
          </div>
        </template>

        <div class="form-group full">
          <label class="form-label">商品成色与详细描述</label>
          <textarea v-model.trim="form.description" class="textarea" placeholder="描述购买渠道、成色、配件、有无暗病等..." />
        </div>
      </div>

      <div style="display: flex; gap: 10px; margin-top: 8px;">
        <button class="btn btn-primary btn-lg" :disabled="saving" @click="handleSubmit">
          {{ saving ? '提交中...' : (form.id ? '保存修改并重新送审' : '提交审核并发布') }}
        </button>
        <button class="btn btn-outline" @click="resetForm">清空表单</button>
      </div>
    </div>

    <!-- Tab 2: 我发布的商品 -->
    <div v-else class="card">
      <div class="toolbar">
        <select v-model="myQuery.status" class="select" @change="loadMyItems">
          <option value="">全部状态</option>
          <option value="PENDING_AUDIT">待审核</option>
          <option value="ON_SALE">一口价在售</option>
          <option value="AUCTIONING">竞拍中</option>
          <option value="SOLD">已售出</option>
          <option value="UNSOLD">已流拍</option>
          <option value="REJECTED">审核驳回</option>
          <option value="CLOSED">已下架</option>
        </select>
        <select v-model="myQuery.saleMode" class="select" @change="loadMyItems">
          <option value="">全部模式</option>
          <option :value="1">一口价</option>
          <option :value="2">限时竞价</option>
        </select>
        <button class="btn btn-primary" @click="loadMyItems">查询</button>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>ID</th>
              <th>商品</th>
              <th>模式</th>
              <th>价格信息</th>
              <th>状态</th>
              <th>审核意见</th>
              <th>发布时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!myItems.length">
              <td colspan="8" class="empty-box" style="padding: 28px;">暂无我发布的商品</td>
            </tr>
            <tr v-for="it in myItems" :key="it.id">
              <td class="mono">#{{ it.id }}</td>
              <td>
                <div style="font-weight: 500;">{{ it.title }}</div>
                <div class="muted">{{ it.categoryName || `分类#${it.categoryId}` }}</div>
              </td>
              <td>
                <span :class="['tag', SALE_MODE_MAP[it.saleMode]?.cls || 'tag-gray']">
                  {{ SALE_MODE_MAP[it.saleMode]?.label }}
                </span>
              </td>
              <td class="mono">
                <span v-if="it.saleMode === 1">¥{{ formatMoney(it.fixedPrice) }} (库存 {{ it.stock }})</span>
                <span v-else>起拍 ¥{{ formatMoney(it.startPrice) }} / 当前 ¥{{ formatMoney(it.currentBidPrice ?? it.startPrice) }}</span>
                <div v-if="it.saleMode === 2" class="muted">
                  {{ it.auctionEndTime ? `结拍 ${it.auctionEndTime}` : `时长 ${formatDuration(it.auctionDurationMinutes)}，审核通过后开始` }}
                </div>
              </td>
              <td>
                <span :class="['tag', ITEM_STATUS_MAP[it.status]?.cls || 'tag-gray']">
                  {{ ITEM_STATUS_MAP[it.status]?.label || it.status }}
                </span>
              </td>
              <td class="muted">{{ it.auditRemark || '-' }}</td>
              <td>{{ it.createTime }}</td>
              <td>
                <div style="display: flex; gap: 6px;">
                  <button class="btn btn-sm btn-outline" @click="$router.push(`/item/${it.id}`)">详情</button>
                  <button
                    v-if="it.status === 'PENDING_AUDIT' || it.status === 'REJECTED'"
                    class="btn btn-sm btn-outline"
                    @click="startEdit(it)"
                  >编辑</button>
                  <button
                    v-if="it.status === 'ON_SALE' || it.status === 'AUCTIONING' || it.status === 'PENDING_AUDIT'"
                    class="btn btn-sm btn-danger"
                    @click="handleClose(it)"
                  >下架</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="myTotal > 0" class="pagination">
        <span>共 {{ myTotal }} 条</span>
        <button class="btn btn-sm btn-outline" :disabled="myQuery.page <= 1" @click="myQuery.page--; loadMyItems()">上一页</button>
        <span>第 {{ myQuery.page }} 页</span>
        <button class="btn btn-sm btn-outline" :disabled="myQuery.page * myQuery.pageSize >= myTotal" @click="myQuery.page++; loadMyItems()">下一页</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { closeMyItem, listPublicCategories, pageMyItems, publishItem, updateItem, uploadImage } from '../../api/user'
import { AUCTION_DURATION_OPTIONS, formatDuration, formatMoney, ITEM_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

const activeTab = ref('publish')
const categories = ref([])
const uploading = ref(false)
const saving = ref(false)

const form = reactive({
  id: null,
  title: '',
  categoryId: '',
  description: '',
  coverImageUrl: '',
  saleMode: 1,
  fixedPrice: null,
  stock: 1,
  startPrice: null,
  bidIncrement: 50,
  depositAmount: 100,
  auctionDurationMinutes: 1440
})

// 编辑旧商品时，时长可能不在预设选项里（如升级脚本回填的值），补一个选项让下拉框能正常显示
const durationOptions = computed(() => {
  const current = form.auctionDurationMinutes
  if (!current || AUCTION_DURATION_OPTIONS.some((opt) => opt.value === current)) return AUCTION_DURATION_OPTIONS
  return [...AUCTION_DURATION_OPTIONS, { value: current, label: formatDuration(current) }]
})

const myItems = ref([])
const myTotal = ref(0)
const myQuery = reactive({ page: 1, pageSize: 10, status: '', saleMode: '' })

async function loadCategories() {
  try {
    const data = await listPublicCategories()
    categories.value = Array.isArray(data) ? data : []
  } catch {
    categories.value = []
  }
}

async function handleFileChange(e) {
  const file = e.target.files?.[0]
  if (!file) return
  uploading.value = true
  try {
    const url = await uploadImage(file)
    form.coverImageUrl = url
    toast.success('图片上传阿里云 OSS 成功！')
  } finally {
    uploading.value = false
    e.target.value = ''
  }
}

function resetForm() {
  Object.assign(form, {
    id: null,
    title: '',
    categoryId: categories.value[0]?.id || '',
    description: '',
    coverImageUrl: '',
    saleMode: 1,
    fixedPrice: null,
    stock: 1,
    startPrice: null,
    bidIncrement: 50,
    depositAmount: 100,
    auctionDurationMinutes: 1440
  })
}

async function handleSubmit() {
  if (!form.title || !form.categoryId) {
    toast.warn('请填写商品标题并选择分类')
    return
  }
  if (form.saleMode === 2 && Number(form.depositAmount) > Number(form.startPrice)) {
    toast.warn('保证金不能大于起拍价（否则中标后尾款会是负数）')
    return
  }
  const payload = {
    title: form.title,
    categoryId: Number(form.categoryId),
    description: form.description,
    coverImageUrl: form.coverImageUrl,
    saleMode: form.saleMode
  }
  if (form.saleMode === 1) {
    payload.fixedPrice = form.fixedPrice
    payload.stock = form.stock
  } else {
    payload.startPrice = form.startPrice
    payload.bidIncrement = form.bidIncrement
    payload.depositAmount = form.depositAmount
    payload.auctionDurationMinutes = form.auctionDurationMinutes
  }

  saving.value = true
  try {
    if (form.id) {
      await updateItem({ id: form.id, ...payload })
      toast.success('修改成功，已重新提交平台审核')
    } else {
      const id = await publishItem(payload)
      toast.success(`发布成功（商品ID #${id ?? ''}），请前往管理端审核上架！`)
    }
    resetForm()
    activeTab.value = 'mine'
    loadMyItems()
  } finally {
    saving.value = false
  }
}

async function loadMyItems() {
  try {
    const params = { page: myQuery.page, pageSize: myQuery.pageSize }
    if (myQuery.status) params.status = myQuery.status
    if (myQuery.saleMode !== '') params.saleMode = myQuery.saleMode
    const res = await pageMyItems(params)
    myItems.value = res?.records || []
    myTotal.value = res?.total || 0
  } catch {
    myItems.value = []
    myTotal.value = 0
  }
}

function switchToMine() {
  activeTab.value = 'mine'
  loadMyItems()
}

function startEdit(it) {
  Object.assign(form, {
    id: it.id,
    title: it.title,
    categoryId: it.categoryId,
    description: it.description || '',
    coverImageUrl: it.coverImageUrl || '',
    saleMode: it.saleMode,
    fixedPrice: it.fixedPrice,
    stock: it.stock ?? 1,
    startPrice: it.startPrice,
    bidIncrement: it.bidIncrement,
    depositAmount: it.depositAmount,
    auctionDurationMinutes: it.auctionDurationMinutes ?? 1440
  })
  activeTab.value = 'publish'
}

async function handleClose(it) {
  if (!confirm(`确认下架商品「${it.title}」吗？`)) return
  await closeMyItem(it.id)
  toast.success('商品已下架')
  loadMyItems()
}

onMounted(loadCategories)
</script>

<style scoped>
.upload-card {
  display: flex;
  gap: 16px;
  align-items: center;
  padding: 14px;
  border: 1px dashed var(--border-strong);
  border-radius: 10px;
  background: var(--surface-subtle);
}
.upload-preview {
  width: 110px;
  height: 90px;
  border-radius: 8px;
  background: #e2e8f0;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.upload-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
</style>
