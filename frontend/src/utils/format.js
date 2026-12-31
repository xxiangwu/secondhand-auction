export const ITEM_STATUS_MAP = {
  PENDING_AUDIT: { label: '待审核', cls: 'tag-warning' },
  ON_SALE: { label: '一口价在售', cls: 'tag-primary' },
  AUCTIONING: { label: '竞拍中', cls: 'tag-accent' },
  SOLD: { label: '已售出', cls: 'tag-info' },
  UNSOLD: { label: '已流拍', cls: 'tag-gray' },
  CLOSED: { label: '已下架', cls: 'tag-gray' },
  REJECTED: { label: '审核驳回', cls: 'tag-danger' }
}

export const ORDER_STATUS_MAP = {
  PENDING_PAY: { label: '待支付', cls: 'tag-warning' },
  PAID: { label: '待发货', cls: 'tag-info' },
  SHIPPED: { label: '待收货', cls: 'tag-accent' },
  COMPLETED: { label: '已完成', cls: 'tag-primary' },
  CANCELLED: { label: '已取消', cls: 'tag-gray' }
}

export const DEPOSIT_STATUS_MAP = {
  FROZEN: { label: '冻结中', cls: 'tag-warning' },
  DEDUCTED: { label: '已抵扣货款', cls: 'tag-info' },
  REFUNDED: { label: '已退还', cls: 'tag-primary' },
  FORFEITED: { label: '违约罚没', cls: 'tag-danger' }
}

export const LEDGER_TYPE_MAP = {
  RECHARGE: '模拟充值',
  FREEZE_DEPOSIT: '参拍冻结保证金',
  UNFREEZE_REFUND: '退还保证金',
  DEDUCT_DEPOSIT: '保证金抵扣货款',
  PAY_ORDER: '支付货款/尾款',
  SETTLE_SELLER: '确认收货打款结算',
  ORDER_REFUND: '订单退款（卖家未发货）',
  FORFEIT_DEPOSIT: '违约罚没保证金',
  COMPENSATE_SELLER: '买家违约赔付'
}

export const SALE_MODE_MAP = {
  1: { label: '一口价直卖', cls: 'tag-primary' },
  2: { label: '限时竞价拍卖', cls: 'tag-accent' }
}

export const ROLE_MAP = {
  USER: { label: '普通用户', cls: 'tag-info' },
  ADMIN: { label: '平台管理员', cls: 'tag-danger' }
}

export function formatMoney(val) {
  if (val === null || val === undefined || val === '') return '0.00'
  const num = Number(val)
  return Number.isNaN(num) ? String(val) : num.toFixed(2)
}

/** 带正负号的金额：+100.00 / -200.00 / 0.00 */
export function formatSignedMoney(val) {
  const num = Number(val || 0)
  return `${num > 0 ? '+' : ''}${formatMoney(num)}`
}

/** 竞拍时长（分钟）转成可读文字：1440 -> 1 天 */
export function formatDuration(minutes) {
  const m = Number(minutes)
  if (!m) return '--'
  if (m % 1440 === 0) return `${m / 1440} 天`
  if (m % 60 === 0) return `${m / 60} 小时`
  return `${m} 分钟`
}

/** 卖家可选的竞拍时长（后端校验范围 10 ~ 10080 分钟），审核通过后才开始计时 */
export const AUCTION_DURATION_OPTIONS = [10, 30, 60, 360, 720, 1440, 4320, 10080].map((value) => ({
  value,
  label: value === 10 ? '10 分钟（联调测试用）' : formatDuration(value)
}))

export function formatCountdown(endTimeStr, nowMs) {
  if (!endTimeStr) return '--'
  // 后端返回的是北京时间，补上 +08:00，浏览器在哪个时区倒计时都准
  const endMs = new Date(String(endTimeStr).replace(' ', 'T') + '+08:00').getTime()
  if (Number.isNaN(endMs)) return endTimeStr
  const diff = endMs - nowMs
  if (diff <= 0) return '已结拍'
  const totalSec = Math.floor(diff / 1000)
  const d = Math.floor(totalSec / 86400)
  const h = Math.floor((totalSec % 86400) / 3600)
  const m = Math.floor((totalSec % 3600) / 60)
  const s = totalSec % 60
  const pad = (n) => String(n).padStart(2, '0')
  return d > 0 ? `${d}天 ${pad(h)}:${pad(m)}:${pad(s)}` : `${pad(h)}:${pad(m)}:${pad(s)}`
}
