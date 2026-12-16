<template>
  <div class="toast-stack">
    <div v-for="t in toastState.items" :key="t.id" :class="['toast-item', `toast-${t.type}`]">
      {{ t.message }}
    </div>
  </div>
</template>

<script setup>
import { toastState } from '../utils/store'
</script>

<style scoped>
.toast-stack {
  position: fixed;
  top: 72px;
  right: 20px;
  z-index: 2000;
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 420px;
  pointer-events: none;
}
.toast-item {
  padding: 10px 15px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 500;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14);
  pointer-events: auto;
  word-break: break-word;
}
.toast-success { background: #065f46; color: #fff; }
.toast-error { background: #991b1b; color: #fff; }
.toast-warn { background: #92400e; color: #fff; }
.toast-info { background: #1e3a8a; color: #fff; }
</style>
