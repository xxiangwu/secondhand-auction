<template>
  <div>
    <div v-if="!authState.userToken" class="warn-banner">
      请先 <router-link to="/login" style="text-decoration: underline; font-weight: 600;">登录普通用户账号</router-link> 查看模拟钱包与保证金记录。
    </div>

    <div class="wallet-grid">
      <div class="card balance-card">
        <div class="muted">可用余额（元）</div>
        <div class="price" style="font-size: 32px; color: var(--primary); margin: 4px 0;">
          ¥{{ formatMoney(wallet?.availableBalance) }}
        </div>
        <div class="muted">最后更新：{{ wallet?.updateTime || '--' }}</div>
      </div>

      <div class="card balance-card">
        <div class="muted">冻结保证金（元）</div>
        <div class="price" style="font-size: 32px; margin: 4px 0;">
          ¥{{ formatMoney(wallet?.frozenBalance) }}
        </div>
        <div class="muted">落标后由系统异步退回可用余额</div>
      </div>

      <div class="card">
        <div style="font-weight: 600; margin-bottom: 10px;">模拟钱包充值（POST /user/wallet/recharge）</div>
        <div style="display: flex; gap: 8px; margin-bottom: 8px;">
          <input v-model.number="rechargeForm.amount" type="number" step="0.01" class="input" placeholder="充值金额" />
          <button class="btn btn-primary" :disabled="recharging" @click="handleRecharge">立即充值</button>
        </div>
        <div style="display: flex; gap: 6px; flex-wrap: wrap;">
          <button class="btn btn-sm btn-outline" @click="rechargeForm.amount = 500">+500</button>
          <button class="btn btn-sm btn-outline" @click="rechargeForm.amount = 2000">+2000</button>
          <button class="btn btn-sm btn-outline" @click="rechargeForm.amount = 10000">+10000</button>
        </div>
      </div>
    </div>

    <div class="tabs" style="margin-top: 20px;">
      <button :class="['tab-btn', activeTab === 'ledgers' ? 'active' : '']" @click="activeTab = 'ledgers'; loadLedgers()">
        资金流水明细
      </button>
      <button :class="['tab-btn', activeTab === 'deposits' ? 'active' : '']" @click="activeTab = 'deposits'; loadDeposits()">
        我的竞拍保证金
      </button>
    </div>

    <!-- 资金流水 -->
    <div v-if="activeTab === 'ledgers'" class="card">
      <div class="toolbar">
        <select v-model="ledgerQuery.bizType" class="select" @change="ledgerQuery.page = 1; loadLedgers()">
          <option value="">全部流水类型</option>
          <option v-for="(label, key) in LEDGER_TYPE_MAP" :key="key" :value="key">{{ label }} ({{ key }})</option>
        </select>
        <button class="btn btn-outline" @click="loadAll">刷新</button>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>业务单号</th>
              <th>流水类型</th>
              <th>金额</th>
              <th>可用余额变动</th>
              <th>冻结余额变动</th>
              <th>变动后可用</th>
              <th>变动后冻结</th>
              <th>备注</th>
              <th>记账时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!ledgers.length">
              <td colspan="9" class="empty-box" style="padding: 26px;">暂无资金流水记录</td>
            </tr>
            <tr v-for="l in ledgers" :key="l.id">
              <td class="mono">{{ l.bizNo }}</td>
              <td><span class="tag tag-info">{{ LEDGER_TYPE_MAP[l.bizType] || l.bizType }}</span></td>
              <td class="mono">¥{{ formatMoney(l.amount) }}</td>
              <td class="mono" :style="changeStyle(l.availableChange)">{{ formatSignedMoney(l.availableChange) }}</td>
              <td class="mono" :style="changeStyle(l.frozenChange)">{{ formatSignedMoney(l.frozenChange) }}</td>
              <td class="mono">¥{{ formatMoney(l.availableBalanceAfter) }}</td>
              <td class="mono">¥{{ formatMoney(l.frozenBalanceAfter) }}</td>
              <td class="muted">{{ l.remark || '-' }}</td>
              <td>{{ l.createTime }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="ledgerTotal > 0" class="pagination">
        <span>共 {{ ledgerTotal }} 条</span>
        <button class="btn btn-sm btn-outline" :disabled="ledgerQuery.page <= 1" @click="ledgerQuery.page--; loadLedgers()">上一页</button>
        <span>第 {{ ledgerQuery.page }} 页</span>
        <button class="btn btn-sm btn-outline" :disabled="ledgerQuery.page * ledgerQuery.pageSize >= ledgerTotal" @click="ledgerQuery.page++; loadLedgers()">下一页</button>
      </div>
    </div>

    <!-- 保证金记录 -->
    <div v-else class="card">
      <div class="toolbar">
        <select v-model="depositQuery.status" class="select" @change="depositQuery.page = 1; loadDeposits()">
          <option value="">全部保证金状态</option>
          <option v-for="(info, key) in DEPOSIT_STATUS_MAP" :key="key" :value="key">{{ info.label }}</option>
        </select>
        <button class="btn btn-outline" @click="loadDeposits">刷新</button>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>保证金单号</th>
              <th>拍品</th>
              <th>金额</th>
              <th>状态</th>
              <th>缴纳时间</th>
              <th>退还时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!deposits.length">
              <td colspan="6" class="empty-box" style="padding: 26px;">暂无保证金记录</td>
            </tr>
            <tr v-for="d in deposits" :key="d.id">
              <td class="mono">{{ d.depositNo }}</td>
              <td>
                <router-link :to="`/item/${d.itemId}`" style="color: var(--primary); font-weight: 500;">
                  {{ d.itemTitle || `商品 #${d.itemId}` }}
                </router-link>
              </td>
              <td class="price">¥{{ formatMoney(d.amount) }}</td>
              <td>
                <span :class="['tag', DEPOSIT_STATUS_MAP[d.status]?.cls || 'tag-gray']">
                  {{ DEPOSIT_STATUS_MAP[d.status]?.label || d.status }}
                </span>
              </td>
              <td>{{ d.createTime }}</td>
              <td>{{ d.refundTime || '-' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { getMyWallet, pageMyDeposits, pageWalletLedgers, rechargeWallet } from '../../api/user'
import { DEPOSIT_STATUS_MAP, formatMoney, formatSignedMoney, LEDGER_TYPE_MAP } from '../../utils/format'
import { authState, toast } from '../../utils/store'

// 余额变动：增加为绿色，减少为红色，没变化为灰色
function changeStyle(val) {
  const num = Number(val || 0)
  if (num === 0) return { color: 'var(--text-muted)' }
  return { color: num > 0 ? '#059669' : '#dc2626', fontWeight: 700 }
}

const activeTab = ref('ledgers')
const wallet = ref(null)
const recharging = ref(false)
const rechargeForm = reactive({ amount: 1000, remark: '前端联调模拟充值' })

const ledgers = ref([])
const ledgerTotal = ref(0)
const ledgerQuery = reactive({ page: 1, pageSize: 10, bizType: '' })

const deposits = ref([])
const depositQuery = reactive({ page: 1, pageSize: 10, status: '' })

async function loadWallet() {
  if (!authState.userToken) return
  try {
    wallet.value = await getMyWallet()
  } catch {
    wallet.value = null
  }
}

async function loadLedgers() {
  if (!authState.userToken) return
  try {
    const params = { page: ledgerQuery.page, pageSize: ledgerQuery.pageSize }
    if (ledgerQuery.bizType) params.bizType = ledgerQuery.bizType
    const res = await pageWalletLedgers(params)
    ledgers.value = res?.records || []
    ledgerTotal.value = res?.total || 0
  } catch {
    ledgers.value = []
    ledgerTotal.value = 0
  }
}

async function loadDeposits() {
  if (!authState.userToken) return
  try {
    const params = { page: depositQuery.page, pageSize: depositQuery.pageSize }
    if (depositQuery.status) params.status = depositQuery.status
    const res = await pageMyDeposits(params)
    deposits.value = res?.records || []
  } catch {
    deposits.value = []
  }
}

async function handleRecharge() {
  if (!rechargeForm.amount || Number(rechargeForm.amount) <= 0) {
    toast.warn('请输入大于 0 的充值金额')
    return
  }
  recharging.value = true
  try {
    await rechargeWallet({ amount: Number(rechargeForm.amount), remark: rechargeForm.remark })
    toast.success(`成功充值 ¥${formatMoney(rechargeForm.amount)}`)
    await loadAll()
  } finally {
    recharging.value = false
  }
}

async function loadAll() {
  await Promise.all([loadWallet(), loadLedgers()])
}

onMounted(loadAll)
</script>

<style scoped>
.wallet-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}
@media (max-width: 860px) {
  .wallet-grid { grid-template-columns: 1fr; }
}
.balance-card {
  display: flex;
  flex-direction: column;
  justify-content: center;
}
</style>
