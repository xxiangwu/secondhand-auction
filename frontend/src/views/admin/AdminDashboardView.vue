<template>
  <div>
    <!-- 运营指标卡片 -->
    <div class="stat-grid">
      <div class="card stat-card">
        <div class="muted">待审核商品数</div>
        <div class="stat-val" style="color: var(--warning);">{{ overview?.pendingAuditItems ?? '--' }}</div>
      </div>
      <div class="card stat-card">
        <div class="muted">一口价在售商品</div>
        <div class="stat-val" style="color: var(--primary);">{{ overview?.onSaleItems ?? '--' }}</div>
      </div>
      <div class="card stat-card">
        <div class="muted">正在竞拍中商品</div>
        <div class="stat-val" style="color: var(--accent);">{{ overview?.auctioningItems ?? '--' }}</div>
      </div>
      <div class="card stat-card">
        <div class="muted">今日新增用户</div>
        <div class="stat-val">{{ overview?.todayNewUsers ?? '--' }}</div>
      </div>
      <div class="card stat-card">
        <div class="muted">今日订单总数</div>
        <div class="stat-val">{{ overview?.todayOrderCount ?? '--' }}</div>
      </div>
      <div class="card stat-card">
        <div class="muted">今日已支付成交额</div>
        <div class="stat-val" style="color: var(--accent);">
          ¥{{ overview ? formatMoney(overview.todayTurnover) : '--' }}
        </div>
      </div>
    </div>

    <!-- 审计日志 -->
    <div class="card" style="margin-top: 18px;">
      <div class="card-header">
        <h3 class="card-title">后台操作审计日志（GET /admin/dashboard/audit-logs · 仅 ADMIN）</h3>
        <button class="btn btn-sm btn-outline" @click="loadAll">刷新全部</button>
      </div>

      <div class="toolbar">
        <input v-model.trim="logQuery.module" class="input" placeholder="模块（如 ITEM_AUDIT）" @keyup.enter="loadLogs" />
        <input v-model.trim="logQuery.operatorId" class="input" placeholder="操作人ID" @keyup.enter="loadLogs" />
        <select v-model="logQuery.success" class="select" @change="logQuery.page = 1; loadLogs()">
          <option value="">全部结果</option>
          <option :value="1">成功</option>
          <option :value="0">失败</option>
        </select>
        <button class="btn btn-primary" @click="logQuery.page = 1; loadLogs()">搜索</button>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>ID</th>
              <th>操作人</th>
              <th>模块 / 动作</th>
              <th>请求 URI</th>
              <th>结果</th>
              <th>耗时</th>
              <th>操作时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!logs.length">
              <td colspan="7" class="empty-box" style="padding: 26px;">暂无审计日志记录</td>
            </tr>
            <tr v-for="l in logs" :key="l.id">
              <td class="mono">#{{ l.id }}</td>
              <td>#{{ l.operatorId }} <span class="tag tag-gray">{{ l.operatorRole }}</span></td>
              <td>
                <div style="font-weight: 500;">{{ l.module }}</div>
                <div class="muted">{{ l.action }}</div>
              </td>
              <td class="mono" style="font-size: 12px;">{{ l.requestUri }}</td>
              <td>
                <span :class="['tag', l.success === 1 ? 'tag-primary' : 'tag-danger']">
                  {{ l.success === 1 ? '成功' : '异常' }}
                </span>
                <div v-if="l.errorMessage" class="muted">{{ l.errorMessage }}</div>
              </td>
              <td class="mono">{{ l.costMs }}ms</td>
              <td>{{ l.createTime }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="logTotal > 0" class="pagination">
        <span>共 {{ logTotal }} 条</span>
        <button class="btn btn-sm btn-outline" :disabled="logQuery.page <= 1" @click="logQuery.page--; loadLogs()">上一页</button>
        <span>第 {{ logQuery.page }} 页</span>
        <button class="btn btn-sm btn-outline" :disabled="logQuery.page * logQuery.pageSize >= logTotal" @click="logQuery.page++; loadLogs()">下一页</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { getDashboardOverview, pageAuditLogs } from '../../api/admin'
import { formatMoney } from '../../utils/format'
import { authState } from '../../utils/store'

const overview = ref(null)
const logs = ref([])
const logTotal = ref(0)
const logQuery = reactive({ page: 1, pageSize: 10, module: '', operatorId: '', success: '' })

async function loadOverview() {
  if (!authState.adminToken) return
  try {
    overview.value = await getDashboardOverview()
  } catch {
    overview.value = null
  }
}

async function loadLogs() {
  if (!authState.adminToken) return
  try {
    const params = { page: logQuery.page, pageSize: logQuery.pageSize }
    if (logQuery.module) params.module = logQuery.module
    if (logQuery.operatorId) params.operatorId = Number(logQuery.operatorId)
    if (logQuery.success !== '') params.success = logQuery.success
    const res = await pageAuditLogs(params)
    logs.value = res?.records || []
    logTotal.value = res?.total || 0
  } catch {
    logs.value = []
    logTotal.value = 0
  }
}

function loadAll() {
  loadOverview()
  loadLogs()
}

onMounted(loadAll)
</script>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}
@media (max-width: 900px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
.stat-card {
  padding: 16px 18px;
}
.stat-val {
  font-size: 28px;
  font-weight: 700;
  margin-top: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
</style>
