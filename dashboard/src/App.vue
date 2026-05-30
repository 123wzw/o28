<template>
  <div class="dashboard-container">
    <header class="dashboard-header">
      <h1 class="dashboard-title">电商实时数据监控大屏</h1>
      <div class="dashboard-time">
        <span class="pulse">●</span>
        {{ currentTime }} | 系统运行中
      </div>
    </header>

    <div class="dashboard-content">
      <div class="stats-row">
        <div class="stat-card">
          <div class="stat-label">今日累计 GMV</div>
          <div class="stat-value">
            {{ formatNumber(dashboardData.total_gmv_today) }}
            <span class="stat-unit">元</span>
          </div>
          <div class="stat-trend trend-up">↑ 12.5% 较昨日</div>
        </div>

        <div class="stat-card">
          <div class="stat-label">今日订单数</div>
          <div class="stat-value">
            {{ formatNumber(dashboardData.total_orders_today) }}
            <span class="stat-unit">单</span>
          </div>
          <div class="stat-trend trend-up">↑ 8.3% 较昨日</div>
        </div>

        <div class="stat-card">
          <div class="stat-label">平均转化率</div>
          <div class="stat-value">
            {{ dashboardData.avg_conversion_rate }}
            <span class="stat-unit">%</span>
          </div>
          <div class="stat-trend trend-down">↓ 1.2% 较昨日</div>
        </div>

        <div class="stat-card">
          <div class="stat-label">近5秒 GMV</div>
          <div class="stat-value">
            {{ formatNumber(dashboardData.realtime_stats.last_5s_gmv) }}
            <span class="stat-unit">元</span>
          </div>
          <div class="stat-trend trend-up">
            {{ dashboardData.realtime_stats.last_5s_orders }} 单/5秒
          </div>
        </div>
      </div>

      <div class="chart-panel">
        <div class="chart-panel-header">
          <span class="chart-title">GMV 趋势</span>
          <span class="chart-badge">近60分钟</span>
        </div>
        <div class="chart-container">
          <GmvTrend :data="dashboardData.gmv_trend" />
        </div>
      </div>

      <div class="chart-panel panel-map">
        <div class="chart-panel-header">
          <span class="chart-title">全国销售分布</span>
          <span class="chart-badge">实时</span>
        </div>
        <div class="chart-container">
          <ChinaMap :data="dashboardData.province_rank" />
        </div>
      </div>

      <div class="chart-panel">
        <div class="chart-panel-header">
          <span class="chart-title">省份销售排行</span>
          <span class="chart-badge">近5分钟</span>
        </div>
        <div class="rank-list">
          <ProvinceRank :data="dashboardData.province_rank" />
        </div>
      </div>

      <div class="chart-panel">
        <div class="chart-panel-header">
          <span class="chart-title">转化率趋势</span>
          <span class="chart-badge">近60分钟</span>
        </div>
        <div class="chart-container">
          <ConversionTrend :data="dashboardData.conversion_trend" />
        </div>
      </div>

      <div class="chart-panel">
        <div class="chart-panel-header">
          <span class="chart-title">品类销售排行</span>
          <span class="chart-badge">近5分钟</span>
        </div>
        <div class="rank-list">
          <CategoryRank :data="dashboardData.category_rank" />
        </div>
      </div>

      <div class="chart-panel panel-full-width">
        <RiskRadar />
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import dayjs from 'dayjs'
import { getDashboardData } from './api.js'
import GmvTrend from './components/GmvTrend.vue'
import ConversionTrend from './components/ConversionTrend.vue'
import ChinaMap from './components/ChinaMap.vue'
import ProvinceRank from './components/ProvinceRank.vue'
import CategoryRank from './components/CategoryRank.vue'
import RiskRadar from './components/RiskRadar.vue'

const currentTime = ref('')
let timer = null
let dataTimer = null

const dashboardData = ref({
  total_gmv_today: 0,
  total_orders_today: 0,
  avg_conversion_rate: 0,
  realtime_stats: {
    last_5s_gmv: 0,
    last_5s_orders: 0,
    timestamp: 0
  },
  gmv_trend: [],
  conversion_trend: [],
  province_rank: [],
  category_rank: []
})

const formatNumber = (num) => {
  if (num >= 100000000) {
    return (num / 100000000).toFixed(2) + '亿'
  } else if (num >= 10000) {
    return (num / 10000).toFixed(2) + '万'
  }
  return Number(num).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}

const updateTime = () => {
  currentTime.value = dayjs().format('YYYY-MM-DD HH:mm:ss')
}

const fetchData = async () => {
  try {
    const data = await getDashboardData()
    dashboardData.value = data
  } catch (e) {
    console.error('Fetch data error:', e)
  }
}

onMounted(() => {
  updateTime()
  fetchData()
  timer = setInterval(updateTime, 1000)
  dataTimer = setInterval(fetchData, 5000)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
  if (dataTimer) clearInterval(dataTimer)
})
</script>
