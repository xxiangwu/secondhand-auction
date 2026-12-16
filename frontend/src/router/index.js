import { createRouter, createWebHashHistory } from 'vue-router'

import UserLayout from '../views/user/UserLayout.vue'
import MarketView from '../views/user/MarketView.vue'
import ItemDetailView from '../views/user/ItemDetailView.vue'
import SellView from '../views/user/SellView.vue'
import WalletView from '../views/user/WalletView.vue'
import OrdersView from '../views/user/OrdersView.vue'
import UserAuthView from '../views/user/UserAuthView.vue'
import ProfileView from '../views/user/ProfileView.vue'

import AdminLoginView from '../views/admin/AdminLoginView.vue'
import AdminLayout from '../views/admin/AdminLayout.vue'
import AdminDashboardView from '../views/admin/AdminDashboardView.vue'
import AdminCategoryView from '../views/admin/AdminCategoryView.vue'
import AdminItemAuditView from '../views/admin/AdminItemAuditView.vue'
import AdminUserView from '../views/admin/AdminUserView.vue'
import AdminOrderView from '../views/admin/AdminOrderView.vue'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/',
      component: UserLayout,
      redirect: '/market',
      children: [
        { path: 'market', component: MarketView, meta: { title: '逛市场' } },
        { path: 'item/:id', component: ItemDetailView, meta: { title: '商品详情' } },
        { path: 'sell', component: SellView, meta: { title: '卖闲置与发布' } },
        { path: 'orders', component: OrdersView, meta: { title: '我的订单' } },
        { path: 'wallet', component: WalletView, meta: { title: '我的钱包' } },
        { path: 'profile', component: ProfileView, meta: { title: '个人中心' } },
        { path: 'login', component: UserAuthView, meta: { title: '用户登录/注册' } }
      ]
    },
    {
      path: '/admin/login',
      component: AdminLoginView,
      meta: { title: '管理端登录' }
    },
    {
      path: '/admin',
      component: AdminLayout,
      redirect: '/admin/dashboard',
      children: [
        { path: 'dashboard', component: AdminDashboardView, meta: { title: '工作台与审计日志' } },
        { path: 'categories', component: AdminCategoryView, meta: { title: '商品分类管理' } },
        { path: 'items', component: AdminItemAuditView, meta: { title: '商品审核与监管' } },
        { path: 'users', component: AdminUserView, meta: { title: '账号与权限管理' } },
        { path: 'orders', component: AdminOrderView, meta: { title: '全平台订单监管' } }
      ]
    }
  ]
})

export default router
