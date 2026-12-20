import { userHttp } from './http'

// 通用接口
export const checkHealth = () => userHttp.get('/common/health', { silentError: true })

export const uploadImage = (file) => {
  const formData = new FormData()
  formData.append('file', file)
  return userHttp.post('/user/common/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

// 分类接口
export const listPublicCategories = () => userHttp.get('/user/category/list', { silentError: true })

// 用户认证与资料接口
export const userRegister = (data) => userHttp.post('/user/user/register', data)
export const userLogin = (data) => userHttp.post('/user/user/login', data)
export const userLogout = () => userHttp.post('/user/user/logout')
export const getUserProfile = () => userHttp.get('/user/user/profile')
export const updateUserProfile = (data) => userHttp.put('/user/user/profile', data)
export const updateUserPassword = (data) => userHttp.put('/user/user/password', data)

// 模拟钱包接口
export const getMyWallet = () => userHttp.get('/user/wallet/balance')
export const rechargeWallet = (data) => userHttp.post('/user/wallet/recharge', data)
export const pageWalletLedgers = (params) => userHttp.get('/user/wallet/ledgers', { params })

// 商品浏览与发布管理接口（买家 + 卖家合一）
export const pageMarketItems = (params) => userHttp.get('/user/item/page', { params })
export const getItemDetail = (id) => userHttp.get(`/user/item/${id}`)
export const publishItem = (data) => userHttp.post('/user/item', data)
export const updateItem = (data) => userHttp.put('/user/item', data)
export const closeMyItem = (id) => userHttp.put(`/user/item/close/${id}`)
export const pageMyItems = (params) => userHttp.get('/user/item/my/page', { params })

// 限时竞价拍卖接口
export const payAuctionDeposit = (itemId) => userHttp.post(`/user/auction/${itemId}/deposit`)
export const submitAuctionBid = (itemId, bidAmount) => userHttp.post(`/user/auction/${itemId}/bid`, { bidAmount })
export const pageItemBids = (itemId, params) => userHttp.get(`/user/auction/${itemId}/bids`, { params })
export const pageMyDeposits = (params) => userHttp.get('/user/auction/my/deposits', { params })

// 交易订单接口（买家 + 卖家共用）
export const createFixedPriceOrder = (itemId, shippingAddress) =>
  userHttp.post(`/user/order/fixed-price/${itemId}`, shippingAddress ? { shippingAddress } : {})
export const payOrder = (orderNo, shippingAddress) =>
  userHttp.put(`/user/order/${orderNo}/pay`, shippingAddress ? { shippingAddress } : {})
export const cancelOrder = (orderNo, cancelReason) =>
  userHttp.put(`/user/order/${orderNo}/cancel`, { cancelReason })
export const shipOrder = (orderNo, trackingNo) =>
  userHttp.put(`/user/order/${orderNo}/ship`, trackingNo ? { trackingNo } : {})
export const confirmOrder = (orderNo) => userHttp.put(`/user/order/${orderNo}/confirm`)
export const pageMyOrders = (params) => userHttp.get('/user/order/page', { params })
export const getMyOrderDetail = (orderNo) => userHttp.get(`/user/order/${orderNo}`)
