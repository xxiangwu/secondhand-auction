<template>
  <div>
    <div style="margin-bottom: 14px; display: flex; justify-content: space-between; align-items: center;">
      <button class="btn btn-sm btn-outline" @click="$router.push('/market')">← 返回市场</button>
      <button class="btn btn-sm btn-outline" @click="loadAll">刷新详情</button>
    </div>

    <div v-if="loading" class="card empty-box">正在加载商品详情 (GET /user/item/{{ itemId }}) ...</div>

    <div v-else-if="!item" class="card empty-box">
      未找到该商品或接口尚未实现。
    </div>

    <template v-else>
      <div class="detail-grid">
        <!-- 左侧图片与商品信息 -->
        <div class="card">
          <div class="detail-img-wrap">
            <img v-if="item.coverImageUrl" :src="item.coverImageUrl" :alt="item.title" />
            <div v-else class="detail-img-empty">暂无封面图</div>
          </div>
          <div style="margin-top: 18px;">
            <h3 style="margin: 0 0 8px;">商品成色与描述</h3>
            <p style="margin: 0; white-space: pre-wrap; color: var(--text-secondary);">
              {{ item.description || '卖家未填写详细描述' }}
            </p>
          </div>
        </div>

        <!-- 右侧交易与竞拍面板 -->
        <div class="card">
          <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 10px;">
            <span :class="['tag', SALE_MODE_MAP[item.saleMode]?.cls || 'tag-gray']">
              {{ SALE_MODE_MAP[item.saleMode]?.label }}
            </span>
            <span :class="['tag', ITEM_STATUS_MAP[item.status]?.cls || 'tag-gray']">
              {{ ITEM_STATUS_MAP[item.status]?.label || item.status }}
            </span>
            <span class="tag tag-gray">{{ item.categoryName || `分类#${item.categoryId}` }}</span>
          </div>

          <h1 style="margin: 0 0 12px; font-size: 21px; line-height: 1.35;">{{ item.title }}</h1>
          <div class="muted" style="margin-bottom: 16px;">
            商品ID：#{{ item.id }} · 卖家：{{ item.sellerNickname || `用户#${item.sellerId}` }} · 发布于 {{ item.createTime }}
          </div>

          <!-- 模式 1：一口价直卖 -->
          <div v-if="item.saleMode === 1" class="trade-panel">
            <div class="big-price-box">
              <span class="muted">一口价</span>
              <div class="price" style="font-size: 30px;">¥{{ formatMoney(item.fixedPrice) }}</div>
              <span class="muted">剩余库存：{{ item.stock ?? 0 }}</span>
            </div>

            <div class="form-group" style="margin-top: 14px;">
              <label class="form-label">收货信息（选填快照，下单后也可支付时补充）</label>
              <input
                v-model.trim="shippingAddress"
                class="input"
                placeholder="例如：小林 13800000004 北京市海淀区xx路xx号"
              />
            </div>

            <button
              class="btn btn-primary btn-lg"
              style="width: 100%;"
              :disabled="submitting || item.status !== 'ON_SALE'"
              @click="handleFixedBuy"
            >
              {{ item.status === 'ON_SALE' ? '立即下单购买（生成15分钟待支付单）' : `当前不可购买（${item.status}）` }}
            </button>
          </div>

          <!-- 模式 2：限时竞价拍卖 -->
          <div v-else class="trade-panel">
            <div class="countdown-banner">
              <div>
                <div style="font-size: 12px; opacity: 0.85;">距结拍剩余时间（最后60秒出价自动延时2分钟）</div>
                <div class="mono" style="font-size: 24px; font-weight: 700;">
                  {{ formatCountdown(item.auctionEndTime, nowMs) }}
                </div>
              </div>
              <div style="text-align: right; font-size: 12px;">
                <div>
                  <span :style="{ color: wsConnected ? '#bbf7d0' : '#fde68a' }">
                    {{ wsConnected ? '● 实时推价已连接' : '○ 实时连接未建立' }}
                  </span>
                </div>
                <div>结拍：{{ item.auctionEndTime || '--' }}</div>
                <div>防偷塔延时：{{ item.extendCount || 0 }} 次</div>
              </div>
            </div>

            <div class="auction-stats">
              <div>
                <div class="muted">当前最高价</div>
                <div class="price" style="font-size: 26px;">
                  ¥{{ formatMoney(item.currentBidPrice ?? item.startPrice) }}
                </div>
                <div class="muted">
                  {{ item.currentBidPrice != null ? `领先者：${item.currentBidderNickname || '匿名用户'}` : '暂无人出价（当前为起拍价）' }}
                </div>
              </div>
              <div class="stat-col">
                <div>起拍价：<strong>¥{{ formatMoney(item.startPrice) }}</strong></div>
                <div>加价幅度：<strong>¥{{ formatMoney(item.bidIncrement) }}</strong></div>
                <div>保证金：<strong>¥{{ formatMoney(item.depositAmount) }}</strong></div>
                <div>累计出价：<strong>{{ item.bidCount || 0 }} 次</strong></div>
              </div>
            </div>

            <!-- 参拍两步操作 -->
            <div class="auction-actions">
              <div class="step-box">
                <div class="step-title">第 1 步：冻结参拍保证金</div>
                <button
                  class="btn btn-outline"
                  style="width: 100%;"
                  :disabled="submitting || item.status !== 'AUCTIONING'"
                  @click="handlePayDeposit"
                >
                  缴纳保证金 ¥{{ formatMoney(item.depositAmount) }}
                </button>
              </div>

              <div class="step-box">
                <div class="step-title">第 2 步：提交竞拍出价（最低 ¥{{ formatMoney(minNextBid) }}）</div>
                <div style="display: flex; gap: 8px;">
                  <input
                    v-model.number="bidAmount"
                    type="number"
                    step="1"
                    class="input"
                    :placeholder="`至少 ${formatMoney(minNextBid)}`"
                  />
                  <button
                    class="btn btn-accent"
                    :disabled="submitting || item.status !== 'AUCTIONING'"
                    @click="handleSubmitBid"
                  >
                    立即出价
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 竞拍出价历史 -->
      <div v-if="item.saleMode === 2" class="card" style="margin-top: 18px;">
        <div class="card-header">
          <h3 class="card-title">出价历史记录（GET /user/auction/{{ item.id }}/bids）</h3>
          <button class="btn btn-sm btn-outline" @click="loadBids">刷新记录</button>
        </div>

        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>记录ID</th>
                <th>出价人</th>
                <th>出价金额</th>
                <th>防偷塔延时</th>
                <th>出价时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="!bids.length">
                <td colspan="5" class="empty-box" style="padding: 24px;">暂无出价记录，快来抢沙发！</td>
              </tr>
              <tr v-for="b in bids" :key="b.id">
                <td class="mono">#{{ b.id }}</td>
                <td>{{ b.bidderNickname || '匿名用户' }}</td>
                <td class="price">¥{{ formatMoney(b.bidAmount) }}</td>
                <td>
                  <span v-if="b.triggeredExtension === 1" class="tag tag-warning">触发延时 +2分钟</span>
                  <span v-else class="muted">否</span>
                </td>
                <td>{{ b.createTime }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  createFixedPriceOrder,
  getItemDetail,
  pageItemBids,
  payAuctionDeposit,
  submitAuctionBid
} from '../../api/user'
import { formatCountdown, formatMoney, ITEM_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

const route = useRoute()
const router = useRouter()
const itemId = computed(() => route.params.id)

const item = ref(null)
const bids = ref([])
const loading = ref(false)
const submitting = ref(false)
const shippingAddress = ref('')
const bidAmount = ref('')
const nowMs = ref(Date.now())
const wsConnected = ref(false)
let timer = null
let ws = null
let wsItemId = null

const minNextBid = computed(() => {
  if (!item.value) return 0
  if (item.value.currentBidPrice !== null && item.value.currentBidPrice !== undefined) {
    return Number(item.value.currentBidPrice) + Number(item.value.bidIncrement || 0)
  }
  return Number(item.value.startPrice || 0)
})

async function loadDetail() {
  loading.value = true
  try {
    item.value = await getItemDetail(itemId.value)
    if (item.value?.saleMode === 2) {
      bidAmount.value = minNextBid.value
      await loadBids()
      connectWebSocket()
    } else {
      closeWebSocket()
    }
  } catch {
    item.value = null
  } finally {
    loading.value = false
  }
}

async function loadBids() {
  try {
    const res = await pageItemBids(itemId.value, { page: 1, pageSize: 20 })
    bids.value = res?.records || []
    if (item.value && bids.value.length > 0 && bids.value[0].bidderNickname) {
      item.value.currentBidderNickname = bids.value[0].bidderNickname
    }
  } catch {
    bids.value = []
  }
}

function connectWebSocket() {
  const currentId = String(itemId.value || '')
  if (!currentId) return
  if (ws && wsItemId === currentId && (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING)) {
    return
  }
  closeWebSocket()
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  const url = `${protocol}//${window.location.host}/ws/auctions/${currentId}`
  wsItemId = currentId
  const socket = new WebSocket(url)
  ws = socket

  socket.onopen = () => {
    if (ws === socket) wsConnected.value = true
  }
  socket.onclose = () => {
    if (ws === socket) wsConnected.value = false
  }
  socket.onerror = () => {
    if (ws === socket) wsConnected.value = false
  }
  socket.onmessage = async (event) => {
    if (!item.value) return
    try {
      const msg = JSON.parse(event.data)
      if (String(msg.itemId) !== String(itemId.value)) return
      // 防乱序：只应用更新的出价次数
      if (msg.bidCount != null && (item.value.bidCount || 0) >= msg.bidCount) return

      item.value.currentBidPrice = msg.currentBidPrice
      item.value.bidCount = msg.bidCount
      if (msg.auctionEndTime) {
        item.value.auctionEndTime = msg.auctionEndTime
      }
      if (msg.triggeredExtension === 1) {
        item.value.extendCount = (item.value.extendCount || 0) + 1
      }
      if (!bidAmount.value || Number(bidAmount.value) < minNextBid.value) {
        bidAmount.value = minNextBid.value
      }
      // 非本人提交弹窗期间，提示围观买家有新出价
      if (!submitting.value) {
        if (msg.triggeredExtension === 1) {
          toast.info(`有新出价 ¥${formatMoney(msg.currentBidPrice)}，触发防偷塔延时至 ${msg.auctionEndTime}`)
        } else {
          toast.info(`最新出价更新：¥${formatMoney(msg.currentBidPrice)}（第 ${msg.bidCount} 次出价）`)
        }
      }
      await loadBids()
    } catch {
      // 忽略非 JSON 消息
    }
  }
}

function closeWebSocket() {
  if (ws) {
    ws.close()
    ws = null
  }
  wsItemId = null
  wsConnected.value = false
}

function loadAll() {
  loadDetail()
}

function ensureLogin() {
  if (!authState.userToken) {
    toast.warn('请先登录普通用户账号')
    router.push('/login')
    return false
  }
  return true
}

async function handleFixedBuy() {
  if (!ensureLogin()) return
  submitting.value = true
  try {
    const order = await createFixedPriceOrder(itemId.value, shippingAddress.value)
    toast.success(`下单成功！订单号：${order?.orderNo || ''}，请在 15 分钟内完成支付`)
    router.push('/orders')
  } finally {
    submitting.value = false
  }
}

async function handlePayDeposit() {
  if (!ensureLogin()) return
  submitting.value = true
  try {
    const dep = await payAuctionDeposit(itemId.value)
    toast.success(`保证金冻结成功！单号：${dep?.depositNo || ''}`)
  } finally {
    submitting.value = false
  }
}

async function handleSubmitBid() {
  if (!ensureLogin()) return
  if (!bidAmount.value || Number(bidAmount.value) <= 0) {
    toast.warn('请输入有效的出价金额')
    return
  }
  submitting.value = true
  try {
    const res = await submitAuctionBid(itemId.value, Number(bidAmount.value))
    if (res?.triggeredExtension === 1) {
      toast.success(`出价成功！触发防偷塔延时，结拍时间延至 ${res.auctionEndTime}`)
    } else {
      toast.success(`出价成功！当前最高价 ¥${formatMoney(res?.currentBidPrice ?? bidAmount.value)}`)
    }
    await loadDetail()
  } finally {
    submitting.value = false
  }
}

watch(itemId, () => {
  closeWebSocket()
  loadDetail()
})

onMounted(() => {
  loadDetail()
  timer = setInterval(() => {
    nowMs.value = Date.now()
  }, 1000)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
  closeWebSocket()
})
</script>

<style scoped>
.detail-grid {
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  gap: 18px;
}
@media (max-width: 860px) {
  .detail-grid { grid-template-columns: 1fr; }
}
.detail-img-wrap {
  width: 100%;
  aspect-ratio: 4 / 3;
  border-radius: 10px;
  overflow: hidden;
  background: #f1f5f9;
}
.detail-img-wrap img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.detail-img-empty {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  font-size: 15px;
}
.trade-panel {
  border-top: 1px solid var(--border);
  padding-top: 16px;
}
.big-price-box {
  background: var(--primary-soft);
  padding: 14px 16px;
  border-radius: 10px;
}
.countdown-banner {
  background: linear-gradient(120deg, #ea580c, #f97316);
  color: #fff;
  padding: 14px 16px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.auction-stats {
  margin-top: 14px;
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  background: var(--surface-subtle);
  border-radius: 10px;
  border: 1px solid var(--border);
}
.stat-col {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}
.auction-actions {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.step-box {
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 12px;
}
.step-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 8px;
}
</style>
