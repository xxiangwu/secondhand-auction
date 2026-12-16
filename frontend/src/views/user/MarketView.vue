<template>
  <div>
    <section class="hero card">
      <div>
        <h1>二手好物直卖 · 限时竞价拍卖</h1>
        <p class="muted" style="font-size: 14px; margin: 6px 0 0;">
          同一个账号既是买家也是卖家：一口价秒拍直购，竞拍最后 60 秒防偷塔自动延时 2 分钟。
        </p>
      </div>
      <div style="display: flex; gap: 10px; flex-wrap: wrap;">
        <router-link to="/sell" class="btn btn-primary">+ 发布闲置 / 拍卖</router-link>
        <button class="btn btn-outline" @click="loadAll">刷新市场</button>
      </div>
    </section>

    <div class="card" style="margin-top: 16px;">
      <!-- 分类快捷标签 -->
      <div class="cat-pills">
        <button
          :class="['pill', query.categoryId === '' ? 'active' : '']"
          @click="selectCategory('')"
        >全部分类</button>
        <button
          v-for="cat in categories"
          :key="cat.id"
          :class="['pill', query.categoryId === cat.id ? 'active' : '']"
          @click="selectCategory(cat.id)"
        >{{ cat.name }}</button>
        <span v-if="!categories.length" class="muted" style="margin-left: 6px;">
          （提示：实现 GET /user/category/list 后自动加载分类）
        </span>
      </div>

      <!-- 筛选栏 -->
      <div class="toolbar" style="margin-top: 12px; margin-bottom: 0;">
        <input
          v-model.trim="query.keyword"
          class="input"
          style="min-width: 240px;"
          placeholder="搜索商品标题关键词..."
          @keyup.enter="search"
        />
        <select v-model="query.saleMode" class="select" @change="search">
          <option value="">全部交易模式</option>
          <option :value="1">一口价直卖</option>
          <option :value="2">限时竞价拍卖</option>
        </select>
        <select v-model="query.status" class="select" @change="search">
          <option value="">默认公开状态</option>
          <option value="ON_SALE">一口价在售</option>
          <option value="AUCTIONING">竞拍进行中</option>
          <option value="SOLD">已售出</option>
        </select>
        <button class="btn btn-primary" @click="search">搜索</button>
        <button class="btn btn-outline" @click="reset">重置</button>

        <div style="margin-left: auto; display: flex; gap: 6px; align-items: center;">
          <input
            v-model.trim="jumpId"
            class="input"
            style="width: 110px; min-width: 110px;"
            placeholder="直达商品ID"
            @keyup.enter="goById"
          />
          <button class="btn btn-sm btn-outline" @click="goById">看详情</button>
        </div>
      </div>
    </div>

    <!-- 商品网格 -->
    <div v-if="loading" class="empty-box card" style="margin-top: 16px;">正在请求 GET /user/item/page ...</div>

    <div v-else-if="!items.length" class="empty-box card" style="margin-top: 16px;">
      <p style="font-size: 15px; margin: 0 0 8px;">暂无商品数据</p>
      <p class="muted" style="margin: 0;">
        如果后端尚未实现 <code>GET /user/item/page</code>，可打开右下角「联调日志」查看响应，或先从「管理后台 → 分类管理」/「卖闲置 → OSS上传」开始联调。
      </p>
    </div>

    <div v-else class="item-grid">
      <div
        v-for="item in items"
        :key="item.id"
        class="item-card card"
        @click="$router.push(`/item/${item.id}`)"
      >
        <div class="cover-box">
          <img v-if="item.coverImageUrl" :src="item.coverImageUrl" :alt="item.title" />
          <div v-else class="cover-placeholder">
            <span>{{ item.categoryName || '二手好物' }}</span>
          </div>
          <span :class="['tag cover-mode', SALE_MODE_MAP[item.saleMode]?.cls || 'tag-gray']">
            {{ SALE_MODE_MAP[item.saleMode]?.label || '未知模式' }}
          </span>
        </div>

        <div class="item-body">
          <div class="item-meta-row">
            <span class="tag tag-gray">{{ item.categoryName || `分类#${item.categoryId}` }}</span>
            <span :class="['tag', ITEM_STATUS_MAP[item.status]?.cls || 'tag-gray']">
              {{ ITEM_STATUS_MAP[item.status]?.label || item.status }}
            </span>
          </div>
          <h3 class="item-title">{{ item.title }}</h3>

          <div class="item-price-row">
            <template v-if="item.saleMode === 1">
              <div>
                <span class="muted">一口价 </span>
                <span class="price" style="font-size: 20px;">¥{{ formatMoney(item.fixedPrice) }}</span>
              </div>
              <span class="muted">库存 {{ item.stock ?? 1 }}</span>
            </template>
            <template v-else>
              <div>
                <span class="muted">{{ item.currentBidPrice ? '当前最高 ' : '起拍价 ' }}</span>
                <span class="price" style="font-size: 20px;">
                  ¥{{ formatMoney(item.currentBidPrice ?? item.startPrice) }}
                </span>
              </div>
              <span class="muted">{{ item.bidCount || 0 }} 次出价</span>
            </template>
          </div>

          <div v-if="item.saleMode === 2" class="auction-bar">
            <span>⏱ 距结拍：<strong>{{ formatCountdown(item.auctionEndTime, nowMs) }}</strong></span>
            <span v-if="item.extendCount > 0" class="tag tag-warning">已延时 {{ item.extendCount }} 次</span>
          </div>
          <div v-else class="seller-bar muted">
            <span>卖家：{{ item.sellerNickname || `用户#${item.sellerId}` }}</span>
            <span>{{ item.createTime }}</span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="total > 0" class="pagination">
      <span>共 {{ total }} 件商品</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page <= 1" @click="changePage(query.page - 1)">上一页</button>
      <span>第 {{ query.page }} / {{ totalPages }} 页</span>
      <button class="btn btn-sm btn-outline" :disabled="query.page >= totalPages" @click="changePage(query.page + 1)">下一页</button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listPublicCategories, pageMarketItems } from '../../api/user'
import { formatCountdown, formatMoney, ITEM_STATUS_MAP, SALE_MODE_MAP } from '../../utils/format'

const router = useRouter()
const categories = ref([])
const items = ref([])
const total = ref(0)
const loading = ref(false)
const jumpId = ref('')
const nowMs = ref(Date.now())
let timer = null

const query = reactive({
  page: 1,
  pageSize: 9,
  categoryId: '',
  saleMode: '',
  keyword: '',
  status: ''
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))

async function loadCategories() {
  try {
    const data = await listPublicCategories()
    categories.value = Array.isArray(data) ? data : []
  } catch {
    categories.value = []
  }
}

async function loadItems() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.categoryId !== '') params.categoryId = query.categoryId
    if (query.saleMode !== '') params.saleMode = query.saleMode
    if (query.keyword) params.keyword = query.keyword
    if (query.status) params.status = query.status
    const res = await pageMarketItems(params)
    items.value = res?.records || []
    total.value = res?.total || 0
  } catch {
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function loadAll() {
  loadCategories()
  loadItems()
}

function selectCategory(id) {
  query.categoryId = id
  query.page = 1
  loadItems()
}

function search() {
  query.page = 1
  loadItems()
}

function reset() {
  query.categoryId = ''
  query.saleMode = ''
  query.keyword = ''
  query.status = ''
  query.page = 1
  loadItems()
}

function changePage(p) {
  query.page = p
  loadItems()
}

function goById() {
  if (jumpId.value) router.push(`/item/${jumpId.value}`)
}

onMounted(() => {
  loadAll()
  timer = setInterval(() => {
    nowMs.value = Date.now()
  }, 1000)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<style scoped>
.hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  background: linear-gradient(120deg, #ffffff 0%, #f0fdfa 100%);
}
.hero h1 {
  margin: 0;
  font-size: 22px;
}
.cat-pills {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.pill {
  padding: 5px 13px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: #fff;
  color: var(--text-secondary);
  cursor: pointer;
  font-size: 13px;
}
.pill:hover {
  border-color: var(--primary);
  color: var(--primary);
}
.pill.active {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.item-grid {
  margin-top: 16px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}
@media (max-width: 960px) {
  .item-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 600px) {
  .item-grid { grid-template-columns: 1fr; }
}
.item-card {
  padding: 0;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.item-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow);
}
.cover-box {
  position: relative;
  height: 190px;
  background: #f1f5f9;
  overflow: hidden;
}
.cover-box img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.cover-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  font-weight: 600;
  font-size: 15px;
  background: linear-gradient(135deg, #f1f5f9, #e2e8f0);
}
.cover-mode {
  position: absolute;
  top: 10px;
  left: 10px;
}
.item-body {
  padding: 14px 16px 16px;
}
.item-meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.item-title {
  margin: 8px 0 10px;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 42px;
}
.item-price-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}
.auction-bar {
  margin-top: 10px;
  padding: 7px 10px;
  border-radius: 8px;
  background: var(--accent-soft);
  color: #9a3412;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.seller-bar {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--border);
  display: flex;
  justify-content: space-between;
}
</style>
