<template>
  <div>
    <div v-if="!authState.userToken" class="warn-banner">
      请先 <router-link to="/login" style="text-decoration: underline; font-weight: 600;">登录普通用户账号</router-link> 查看「我买到的」和「我卖出的」订单。
    </div>

    <div class="tabs">
      <button :class="['tab-btn', query.roleType === 'BUYER' ? 'active' : '']" @click="switchRole('BUYER')">
        🛒 我买到的（买家视角）
      </button>
      <button :class="['tab-btn', query.roleType === 'SELLER' ? 'active' : '']" @click="switchRole('SELLER')">
        📦 我卖出的（卖家视角）
      </button>
    </div>

    <div class="card">
      <div class="toolbar">
        <select v-model="query.status" class="select" @change="query.page = 1; loadOrders()">
          <option value="">全部订单状态</option>
          <option v-for="(info, key) in ORDER_STATUS_MAP" :key="key" :value="key">{{ info.label }}</option>
        </select>
        <select v-model="query.saleMode" class="select" @change="query.page = 1; loadOrders()">
          <option value="">全部交易模式</option>
          <option :value="1">一口价直卖</option>
          <option :value="2">限时竞价中标</option>
        </select>
        <button class="btn btn-primary" @click="loadOrders">刷新订单</button>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>订单号</th>
              <th>商品</th>
              <th>模式</th>
              <th>金额明细</th>
              <th>状态</th>
              <th>收货/物流信息</th>
              <th>下单时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!orders.length">
              <td colspan="8" class="empty-box" style="padding: 28px;">暂无订单数据</td>
            </tr>
            <tr v-for="o in orders" :key="o.orderNo">
              <td class="mono">{{ o.orderNo }}</td>
              <td>
                <router-link :to="`/item/${o.itemId}`" style="font-weight: 500; color: var(--primary);">
                  {{ o.itemTitle || `商品 #${o.itemId}` }}
                </router-link>
                <div class="muted">
                  {{ query.roleType === 'BUYER' ? `卖家 #${o.sellerId}` : `买家 #${o.buyerId}` }}
                </div>
              </td>
              <td>
                <span :class="['tag', SALE_MODE_MAP[o.saleMode]?.cls || 'tag-gray']">
                  {{ SALE_MODE_MAP[o.saleMode]?.label }}
                </span>
              </td>
              <td class="mono">
                <div>总价 ¥{{ formatMoney(o.totalAmount) }}</div>
                <div v-if="Number(o.depositDeducted) > 0" class="muted">
                  保证金抵扣 ¥{{ formatMoney(o.depositDeducted) }} · 尾款 ¥{{ formatMoney(o.payableAmount) }}
                </div>
              </td>
              <td>
                <span :class="['tag', ORDER_STATUS_MAP[o.status]?.cls || 'tag-gray']">
                  {{ ORDER_STATUS_MAP[o.status]?.label || o.status }}
                </span>
                <div v-if="o.status === 'PENDING_PAY' && o.payExpireTime" class="muted">
                  截止 {{ o.payExpireTime }}
                </div>
                <div v-if="o.status === 'PAID' && o.shipExpireTime" class="muted">
                  发货截止 {{ o.shipExpireTime }}
                </div>
                <div v-if="o.status === 'SHIPPED' && o.confirmExpireTime" class="muted">
                  {{ o.confirmExpireTime }} 自动确认
                </div>
              </td>
              <td>
                <div class="muted">地址：{{ o.shippingAddress || '未填' }}</div>
                <div class="muted">单号：{{ o.trackingNo || '未发' }}</div>
              </td>
              <td>{{ o.createTime }}</td>
              <td>
                <div style="display: flex; gap: 6px; flex-wrap: wrap;">
                  <button class="btn btn-sm btn-outline" @click="openDetail(o.orderNo)">详情</button>

                  <!-- 买家操作 -->
                  <template v-if="query.roleType === 'BUYER'">
                    <button
                      v-if="o.status === 'PENDING_PAY'"
                      class="btn btn-sm btn-primary"
                      @click="openPayModal(o)"
                    >支付</button>
                    <button
                      v-if="o.status === 'PENDING_PAY'"
                      class="btn btn-sm btn-danger"
                      @click="openCancelModal(o)"
                    >取消</button>
                    <button
                      v-if="o.status === 'SHIPPED'"
                      class="btn btn-sm btn-primary"
                      @click="handleConfirm(o)"
                    >确认收货</button>
                  </template>

                  <!-- 卖家操作 -->
                  <template v-else>
                    <button
                      v-if="o.status === 'PAID'"
                      class="btn btn-sm btn-accent"
                      @click="openShipModal(o)"
                    >发货</button>
                  </template>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="total > 0" class="pagination">
        <span>共 {{ total }} 笔订单</span>
        <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="query.page--; loadOrders()">上一页</button>
        <span>第 {{ query.page }} 页</span>
        <button class="btn btn-sm btn-outline" :disabled="query.page * query.pageSize >= total" @click="query.page++; loadOrders()">下一页</button>
      </div>
    </div>

    <!-- 支付弹窗 -->
    <div v-if="payModal.open" class="modal-mask" @click.self="payModal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>支付订单（PUT /user/order/{{ payModal.orderNo }}/pay）</h3>
          <button class="btn btn-sm btn-ghost" @click="payModal.open = false">✕</button>
        </div>
        <p style="margin: 0 0 12px;">
          本次实际扣除钱包可用余额：<strong class="price">¥{{ formatMoney(payModal.payableAmount) }}</strong>
        </p>
        <div class="form-group">
          <label class="form-label">收货信息（选填，竞拍中标单可在此补充）</label>
          <input v-model.trim="payModal.shippingAddress" class="input" placeholder="收件人 手机号 详细地址" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="payModal.open = false">取消</button>
          <button class="btn btn-primary" @click="submitPay">确认支付</button>
        </div>
      </div>
    </div>

    <!-- 取消订单弹窗 -->
    <div v-if="cancelModal.open" class="modal-mask" @click.self="cancelModal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>取消订单（{{ cancelModal.orderNo }}）</h3>
          <button class="btn btn-sm btn-ghost" @click="cancelModal.open = false">✕</button>
        </div>
        <div v-if="cancelModal.saleMode === 2" class="warn-banner">
          注意：竞拍中标单拒付取消将导致已冻结的保证金被违约罚没（FORFEITED）！
        </div>
        <div class="form-group">
          <label class="form-label">取消原因</label>
          <input v-model.trim="cancelModal.reason" class="input" placeholder="如：不想要了" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="cancelModal.open = false">返回</button>
          <button class="btn btn-danger" @click="submitCancel">确认取消</button>
        </div>
      </div>
    </div>

    <!-- 卖家发货弹窗 -->
    <div v-if="shipModal.open" class="modal-mask" @click.self="shipModal.open = false">
      <div class="modal-box">
        <div class="modal-header">
          <h3>卖家确认发货（{{ shipModal.orderNo }}）</h3>
          <button class="btn btn-sm btn-ghost" @click="shipModal.open = false">✕</button>
        </div>
        <div class="form-group">
          <label class="form-label">快递单号（选填）</label>
          <input v-model.trim="shipModal.trackingNo" class="input" placeholder="如：SF1234567890" />
        </div>
        <div class="modal-footer">
          <button class="btn btn-outline" @click="shipModal.open = false">取消</button>
          <button class="btn btn-accent" @click="submitShip">确认发货</button>
        </div>
      </div>
    </div>

    <!-- 订单详情弹窗 -->
    <div v-if="detailOrder" class="modal-mask" @click.self="detailOrder = null">
      <div class="modal-box">
        <div class="modal-header">
          <h3>订单详情</h3>
          <button class="btn btn-sm btn-ghost" @click="detailOrder = null">✕</button>
        </div>
        <div class="detail-kv">
          <div><span class="muted">订单号：</span><span class="mono">{{ detailOrder.orderNo }}</span></div>
          <div><span class="muted">状态：</span>{{ ORDER_STATUS_MAP[detailOrder.status]?.label || detailOrder.status }}</div>
          <div><span class="muted">商品：</span>{{ detailOrder.itemTitle || `#${detailOrder.itemId}` }}</div>
          <div><span class="muted">买家/卖家ID：</span>买家 #{{ detailOrder.buyerId }} / 卖家 #{{ detailOrder.sellerId }}</div>
          <div><span class="muted">总金额：</span>¥{{ formatMoney(detailOrder.totalAmount) }}</div>
          <div><span class="muted">抵扣保证金：</span>¥{{ formatMoney(detailOrder.depositDeducted) }}</div>
          <div><span class="muted">实付尾款：</span>¥{{ formatMoney(detailOrder.payableAmount) }}</div>
          <div><span class="muted">收货信息：</span>{{ detailOrder.shippingAddress || '未填写' }}</div>
          <div><span class="muted">快递单号：</span>{{ detailOrder.trackingNo || '未发货' }}</div>
          <div><span class="muted">下单时间：</span>{{ detailOrder.createTime || '-' }}</div>
          <div><span class="muted">支付截止：</span>{{ detailOrder.payExpireTime || '-' }}</div>
          <div><span class="muted">发货截止：</span>{{ detailOrder.shipExpireTime || '-' }}</div>
          <div><span class="muted">自动确认收货：</span>{{ detailOrder.confirmExpireTime || '-' }}</div>
          <div><span class="muted">支付时间：</span>{{ detailOrder.payTime || '-' }}</div>
          <div><span class="muted">发货时间：</span>{{ detailOrder.shipTime || '-' }}</div>
          <div><span class="muted">完成时间：</span>{{ detailOrder.completeTime || '-' }}</div>
          <div><span class="muted">取消时间：</span>{{ detailOrder.cancelTime || '-' }} {{ detailOrder.cancelReason ? `(${detailOrder.cancelReason})` : '' }}</div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-primary" @click="detailOrder = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { cancelOrder, confirmOrder, getMyOrderDetail, pageMyOrders, payOrder, shipOrder } from '../../api/user'
import { formatMoney, ORDER_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

const orders = ref([])
const total = ref(0)
const detailOrder = ref(null)
const query = reactive({ roleType: 'BUYER', page: 1, pageSize: 10, status: '', saleMode: '' })

const payModal = reactive({ open: false, orderNo: '', payableAmount: 0, shippingAddress: '' })
const cancelModal = reactive({ open: false, orderNo: '', saleMode: 1, reason: '买家主动取消' })
const shipModal = reactive({ open: false, orderNo: '', trackingNo: '' })

async function loadOrders() {
  if (!authState.userToken) return
  try {
    const params = { roleType: query.roleType, page: query.page, pageSize: query.pageSize }
    if (query.status) params.status = query.status
    if (query.saleMode !== '') params.saleMode = query.saleMode
    const res = await pageMyOrders(params)
    orders.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    orders.value = []
    total.value = 0
  }
}

function switchRole(roleType) {
  query.roleType = roleType
  query.page = 1
  loadOrders()
}

function openPayModal(o) {
  Object.assign(payModal, {
    open: true,
    orderNo: o.orderNo,
    payableAmount: o.payableAmount,
    shippingAddress: o.shippingAddress || ''
  })
}

async function submitPay() {
  await payOrder(payModal.orderNo, payModal.shippingAddress)
  toast.success('订单支付成功！等待卖家发货')
  payModal.open = false
  loadOrders()
}

function openCancelModal(o) {
  Object.assign(cancelModal, { open: true, orderNo: o.orderNo, saleMode: o.saleMode, reason: '买家主动取消' })
}

async function submitCancel() {
  await cancelOrder(cancelModal.orderNo, cancelModal.reason)
  toast.success('订单已取消')
  cancelModal.open = false
  loadOrders()
}

function openShipModal(o) {
  Object.assign(shipModal, { open: true, orderNo: o.orderNo, trackingNo: '' })
}

async function submitShip() {
  await shipOrder(shipModal.orderNo, shipModal.trackingNo)
  toast.success('已确认发货！等待买家确认收货')
  shipModal.open = false
  loadOrders()
}

async function handleConfirm(o) {
  if (!confirm(`确认已收到商品并向卖家结算 ¥${formatMoney(o.totalAmount)} 吗？`)) return
  await confirmOrder(o.orderNo)
  toast.success('已确认收货，货款已结算至卖家钱包！')
  loadOrders()
}

async function openDetail(orderNo) {
  detailOrder.value = await getMyOrderDetail(orderNo)
}

onMounted(loadOrders)
</script>

<style scoped>
.detail-kv {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
}
</style>
