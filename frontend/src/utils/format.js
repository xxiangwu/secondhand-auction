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
  FROZEN: { label: '已冻结', cls: 'tag-warning' },
  DEDUCTED: { label: '中标抵扣', cls: 'tag-info' },
  REFUNDED: { label: '落标已退还', cls: 'tag-primary' },
  FORFEITED: { label: '违约罚没', cls: 'tag-danger' }
}

export const LEDGER_TYPE_MAP = {
  RECHARGE: '模拟充值',
  FREEZE_DEPOSIT: '参拍冻结保证金',
  UNFREEZE_REFUND: '落标退还保证金',
  DEDUCT_DEPOSIT: '中标抵扣货款',
  PAY_ORDER: '支付货款/尾款',
  SETTLE_SELLER: '确认收货打款结算',
  ORDER_REFUND: '订单取消退款'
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

export function formatDateTimeInput(localInput) {
  if (!localInput) return ''
  // <input type="datetime-local"> 返回 "2026-12-16T18:30" -> 转为后端 Jackson 格式 "yyyy-MM-dd HH:mm:ss"
  const normalized = localInput.replace('T', ' ')
  return normalized.length === 16 ? `${normalized}:00` : normalized
}

export function toDateTimeLocal(backendTime) {
  if (!backendTime) return ''
  return String(backendTime).replace(' ', 'T').slice(0, 16)
}

export function formatCountdown(endTimeStr, nowMs) {
  if (!endTimeStr) return '--'
  const endMs = new Date(String(endTimeStr).replace(' ', 'T')).getTime()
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
