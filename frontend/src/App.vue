<template>
  <router-view />
  <ToastContainer />
  <ApiDebugDrawer />
</template>

<script setup>
import ToastContainer from './components/ToastContainer.vue'
import ApiDebugDrawer from './components/ApiDebugDrawer.vue'
</script>
