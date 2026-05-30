<template>
  <div class="rank-container">
    <div
      v-for="(item, index) in displayData"
      :key="item.category"
      class="rank-item"
      :style="{ '--bar-width': getBarWidth(item) }"
    >
      <div class="rank-bar"></div>
      <span class="rank-index">{{ index + 1 }}</span>
      <span class="rank-name">{{ item.category }}</span>
      <span class="rank-value">{{ formatNumber(item.sales_amount) }}</span>
    </div>
    <div v-if="!displayData.length" class="empty-state">
      暂无数据
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  data: {
    type: Array,
    default: () => []
  }
})

const displayData = computed(() => {
  return props.data.slice(0, 10)
})

const maxValue = computed(() => {
  if (!displayData.value.length) return 1
  return Math.max(...displayData.value.map(d => d.sales_amount))
})

const getBarWidth = (item) => {
  const width = (item.sales_amount / maxValue.value) * 100
  return `${Math.max(width, 5)}%`
}

const formatNumber = (num) => {
  if (num >= 10000) {
    return (num / 10000).toFixed(1) + '万'
  }
  return Number(num).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}
</script>

<style scoped>
.rank-container {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rank-item {
  position: relative;
  overflow: hidden;
}

.empty-state {
  text-align: center;
  color: #7aa2c7;
  padding: 40px 0;
  font-size: 14px;
}
</style>
