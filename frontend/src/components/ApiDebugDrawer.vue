<template>
  <div class="debug-fab-wrap">
    <button class="debug-fab" @click="debugState.open = !debugState.open">
      <span>🔌 联调日志</span>
      <span class="debug-count">{{ debugState.logs.length }}</span>
    </button>

    <div v-if="debugState.open" class="debug-drawer">
      <div class="debug-head">
        <div>
          <strong>API 前后端联调实时抓包面板</strong>
          <span class="muted" style="margin-left: 8px;">代理目标：http://localhost:8080</span>
        </div>
        <div style="display: flex; gap: 8px;">
          <button class="btn btn-sm btn-outline" @click="clearApiLogs">清空</button>
          <button class="btn btn-sm btn-ghost" @click="debugState.open = false">关闭</button>
        </div>
      </div>

      <div class="debug-body">
        <div v-if="!debugState.logs.length" class="empty-box" style="padding: 28px;">
          暂无接口调用记录，在页面点击任意功能即可实时查看请求与响应 JSON
        </div>
        <div v-for="log in debugState.logs" :key="log.id" class="log-card">
          <div class="log-summary" @click="toggle(log.id)">
            <span :class="['method-pill', `m-${log.method}`]">{{ log.method }}</span>
            <span class="mono log-url">{{ log.url }}</span>
            <span :class="['tag', log.ok ? 'tag-primary' : 'tag-danger']">
              HTTP {{ log.httpStatus || 'ERR' }} / code {{ log.bizCode }}
            </span>
            <span class="muted">{{ log.durationMs }}ms</span>
            <span class="muted">{{ log.time }}</span>
          </div>
          <div v-if="expanded[log.id]" class="log-detail">
            <div class="log-block">
              <div class="log-block-title">请求参数（{{ log.scope === 'admin' ? '管理端 Token' : '用户端 Token' }}）</div>
              <pre>{{ formatJson(log.reqPayload) }}</pre>
            </div>
            <div class="log-block">
              <div class="log-block-title">后端响应</div>
              <pre>{{ formatJson(log.resBody) }}</pre>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive } from 'vue'
import { clearApiLogs, debugState } from '../utils/store'

const expanded = reactive({})
const toggle = (id) => {
  expanded[id] = !expanded[id]
}
const formatJson = (val) => {
  if (val === null || val === undefined) return '无'
  if (typeof val === 'string') return val
  try {
    return JSON.stringify(val, null, 2)
  } catch {
    return String(val)
  }
}
</script>

<style scoped>
.debug-fab {
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 1500;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  border-radius: 999px;
  border: 1px solid #334155;
  background: #0f172a;
  color: #fff;
  cursor: pointer;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.25);
  font-weight: 500;
}
.debug-count {
  background: #0f766e;
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 12px;
}
.debug-drawer {
  position: fixed;
  right: 20px;
  bottom: 72px;
  width: min(760px, calc(100vw - 40px));
  height: 440px;
  background: #fff;
  border: 1px solid var(--border-strong);
  border-radius: 12px;
  box-shadow: 0 18px 50px rgba(15, 23, 42, 0.22);
  z-index: 1500;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.debug-head {
  padding: 12px 16px;
  border-bottom: 1px solid var(--border);
  background: #f8fafc;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.debug-body {
  flex: 1;
  overflow-y: auto;
  padding: 10px 14px;
}
.log-card {
  border: 1px solid var(--border);
  border-radius: 8px;
  margin-bottom: 8px;
  overflow: hidden;
}
.log-summary {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  cursor: pointer;
  background: #fff;
  flex-wrap: wrap;
}
.log-summary:hover {
  background: #f8fafc;
}
.log-url {
  flex: 1;
  min-width: 180px;
  font-size: 12px;
  word-break: break-all;
}
.method-pill {
  padding: 1px 6px;
  border-radius: 4px;
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}
.m-GET { background: #2563eb; }
.m-POST { background: #059669; }
.m-PUT { background: #d97706; }
.m-DELETE { background: #dc2626; }
.log-detail {
  border-top: 1px solid var(--border);
  background: #f8fafc;
  padding: 10px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.log-block-title {
  font-size: 11px;
  font-weight: 600;
  color: var(--text-muted);
  margin-bottom: 4px;
}
.log-block pre {
  margin: 0;
  padding: 8px;
  background: #0f172a;
  color: #e2e8f0;
  border-radius: 6px;
  font-size: 11px;
  max-height: 180px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
