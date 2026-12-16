import { adminHttp } from './http'

// 后台登录与鉴权
export const adminLogin = (data) => adminHttp.post('/admin/auth/login', data)
export const adminLogout = () => adminHttp.post('/admin/auth/logout')

// 商品分类管理
export const createCategory = (data) => adminHttp.post('/admin/category', data)
export const updateCategory = (data) => adminHttp.put('/admin/category', data)
export const pageCategories = (params) => adminHttp.get('/admin/category/page', { params })
export const updateCategoryStatus = (status, id) =>
  adminHttp.put(`/admin/category/status/${status}`, null, { params: { id } })
export const deleteCategory = (id) => adminHttp.delete('/admin/category', { params: { id } })
export const listAdminCategories = (status) =>
  adminHttp.get('/admin/category/list', { params: status !== '' && status !== undefined ? { status } : {} })

// 商品审核与监管
export const pageAdminItems = (params) => adminHttp.get('/admin/item/page', { params })
export const getAdminItemDetail = (id) => adminHttp.get(`/admin/item/${id}`)
export const auditAdminItem = (id, data) => adminHttp.put(`/admin/item/${id}/audit`, data)
export const forceCloseAdminItem = (id, reason) => adminHttp.put(`/admin/item/${id}/force-close`, { reason })

// 账号管理
export const pageAdminUsers = (params) => adminHttp.get('/admin/user/page', { params })
export const getAdminUserDetail = (id) => adminHttp.get(`/admin/user/${id}`)
export const createAdminAccount = (data) => adminHttp.post('/admin/user/admin', data)
export const updateUserStatus = (status, id) =>
  adminHttp.put(`/admin/user/status/${status}`, null, { params: { id } })

// 全平台订单监管
export const pageAdminOrders = (params) => adminHttp.get('/admin/order/page', { params })
export const getAdminOrderDetail = (orderNo) => adminHttp.get(`/admin/order/${orderNo}`)

// 工作台与审计日志
export const getDashboardOverview = () => adminHttp.get('/admin/dashboard/overview')
export const pageAuditLogs = (params) => adminHttp.get('/admin/dashboard/audit-logs', { params })
