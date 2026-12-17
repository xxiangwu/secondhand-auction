<template>
  <div class="card">
    <div class="card-header">
      <h3 class="card-title">全平台订单监管（/admin/order/** · 仅 ADMIN）</h3>
      <button class="btn btn-sm btn-outline" @click="loadOrders">刷新</button>
    </div>

    <div class="toolbar">
      <input v-model.trim="query.orderNo" class="input" placeholder="订单号搜索" @keyup.enter="search" />
      <select v-model="query.saleMode" class="select" @change="search">
        <option value="">全部交易模式</option>
        <option :value="1">一口价直卖</option>
        <option :value="2">限时竞价中标</option>
      </select>
      <select v-model="query.status" class="select" @change="search">
        <option value="">全部状态</option>
        <option v-for="(info, key) in ORDER_STATUS_MAP" :key="key" :value="key">{{ info.label }}</option>
      </select>
      <button class="btn btn-primary" @click="search">搜索</button>
      <button class="btn btn-outline" @click="reset">重置</button>
    </div>

    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>订单号</th>
            <th>商品</th>
            <th>买家 / 卖家</th>
            <th>模式</th>
            <th>总价 / 抵扣 / 实付</th>
            <th>状态</th>
            <th>下单时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!rows.length">
            <td colspan="8" class="empty-box" style="padding: 28px;">暂无平台订单数据</td>
          </tr>
          <tr v-for="o in rows" :key="o.orderNo">
            <td class="mono">{{ o.orderNo }}</td>
            <td>{{ o.itemTitle || `商品 #${o.itemId}` }}</td>
            <td class="mono">买#{{ o.buyerId }} / 卖#{{ o.sellerId }}</td>
            <td>
              <span :class="['tag', SALE_MODE_MAP[o.saleMode]?.cls || 'tag-gray']">
                {{ SALE_MODE_MAP[o.saleMode]?.label }}
              </span>
            </td>
            <td class="mono" style="font-size: 12px;">
              ¥{{ formatMoney(o.totalAmount) }} / -¥{{ formatMoney(o.depositDeducted) }} / ¥{{ formatMoney(o.payableAmount) }}
            </td>
            <td>
              <span :class="['tag', ORDER_STATUS_MAP[o.status]?.cls || 'tag-gray']">
                {{ ORDER_STATUS_MAP[o.status]?.label || o.status }}
              </span>
            </td>
            <td>{{ o.createTime }}</td>
            <td>
              <button class="btn btn-sm btn-outline" @click="openDetail(o.orderNo)">详情</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="total > 0" class="pagination">
      <span>共 {{ total }} 笔</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="query.page--; loadOrders()">上一页</button>
      <span>第 {{ query.page }} 页</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page * query.pageSize >= total" @click="query.page++; loadOrders()">下一页</button>
    </div>

    <div v-if="detail" class="modal-mask" @click.self="detail = null">
      <div class="modal-box">
        <div class="modal-header">
          <h3>平台订单详情</h3>
          <button class="btn btn-sm btn-ghost" @click="detail = null">✕</button>
        </div>
        <div style="display: flex; flex-direction: column; gap: 7px; font-size: 13px;">
          <div><strong>订单号：</strong><span class="mono">{{ detail.orderNo }}</span></div>
          <div><strong>商品：</strong>{{ detail.itemTitle || `#${detail.itemId}` }}</div>
          <div><strong>买家 / 卖家：</strong>买家 #{{ detail.buyerId }} / 卖家 #{{ detail.sellerId }}</div>
          <div><strong>状态：</strong>{{ detail.status }}</div>
          <div><strong>金额：</strong>总计 ¥{{ formatMoney(detail.totalAmount) }}，抵扣 ¥{{ formatMoney(detail.depositDeducted) }}，应付 ¥{{ formatMoney(detail.payableAmount) }}</div>
          <div><strong>收货地址：</strong>{{ detail.shippingAddress || '未填写' }}</div>
          <div><strong>快递单号：</strong>{{ detail.trackingNo || '未发货' }}</div>
          <div><strong>下单时间：</strong>{{ detail.createTime || '-' }}</div>
          <div><strong>截止时间：</strong>支付 {{ detail.payExpireTime || '-' }} / 发货 {{ detail.shipExpireTime || '-' }} / 自动确认收货 {{ detail.confirmExpireTime || '-' }}</div>
          <div><strong>支付时间：</strong>{{ detail.payTime || '-' }}</div>
          <div><strong>发货时间：</strong>{{ detail.shipTime || '-' }}</div>
          <div><strong>完成时间：</strong>{{ detail.completeTime || '-' }}</div>
          <div><strong>取消时间：</strong>{{ detail.cancelTime || '-' }} {{ detail.cancelReason ? `(${detail.cancelReason})` : '' }}</div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-primary" @click="detail = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { getAdminOrderDetail, pageAdminOrders } from '../../api/admin'
import { formatMoney, ORDER_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'
import { authState } from '../../utils/store'

const rows = ref([])
const total = ref(0)
const detail = ref(null)
const query = reactive({ page: 1, pageSize: 10, orderNo: '', saleMode: '', status: '' })

async function loadOrders() {
  if (!authState.adminToken) return
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.orderNo) params.orderNo = query.orderNo
    if (query.saleMode !== '') params.saleMode = query.saleMode
    if (query.status) params.status = query.status
    const res = await pageAdminOrders(params)
    rows.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    rows.value = []
    total.value = 0
  }
}

function search() {
  query.page = 1
  loadOrders()
}

function reset() {
  Object.assign(query, { page: 1, orderNo: '', saleMode: '', status: '' })
  loadOrders()
}

async function openDetail(orderNo) {
  detail.value = await getAdminOrderDetail(orderNo)
}

onMounted(loadOrders)
</script>
