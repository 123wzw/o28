<template>
  <div ref="chartRef" class="chart"></div>
</template>

<script setup>
import { ref, watch, onMounted, onUnmounted } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  data: {
    type: Array,
    default: () => []
  }
})

const chartRef = ref(null)
let chartInstance = null

const formatTime = (minute) => {
  if (!minute || minute.length < 12) return minute
  return `${minute.slice(8, 10)}:${minute.slice(10, 12)}`
}

const initChart = () => {
  if (!chartRef.value) return

  chartInstance = echarts.init(chartRef.value)

  const option = {
    grid: {
      left: '3%',
      right: '4%',
      bottom: '3%',
      top: '10%',
      containLabel: true
    },
    tooltip: {
      trigger: 'axis',
      backgroundColor: 'rgba(16, 32, 58, 0.9)',
      borderColor: 'rgba(0, 212, 255, 0.3)',
      textStyle: {
        color: '#fff'
      },
      formatter: (params) => {
        const conv = params[0]
        const paid = params[1]
        const total = params[2]
        return `
          <div style="padding: 8px;">
            <div style="margin-bottom: 8px; color: #00d4ff;">${conv.name}</div>
            <div style="display: flex; justify-content: space-between; gap: 20px;">
              <span style="color: #a855f7;">● 转化率:</span>
              <span style="font-weight: bold; color: #a855f7;">${conv.value}%</span>
            </div>
            <div style="display: flex; justify-content: space-between; gap: 20px;">
              <span style="color: #22c55e;">● 已支付:</span>
              <span style="font-weight: bold; color: #22c55e;">${paid.value} 单</span>
            </div>
            <div style="display: flex; justify-content: space-between; gap: 20px;">
              <span style="color: #00d4ff;">● 总订单:</span>
              <span style="font-weight: bold; color: #00d4ff;">${total.value} 单</span>
            </div>
          </div>
        `
      }
    },
    legend: {
      data: ['转化率', '已支付', '总订单'],
      textStyle: {
        color: '#7aa2c7'
      },
      top: 0,
      right: 0
    },
    xAxis: {
      type: 'category',
      data: [],
      axisLine: {
        lineStyle: {
          color: 'rgba(0, 212, 255, 0.3)'
        }
      },
      axisLabel: {
        color: '#7aa2c7',
        fontSize: 10,
        rotate: 45
      },
      splitLine: {
        show: false
      }
    },
    yAxis: [
      {
        type: 'value',
        name: '转化率(%)',
        min: 0,
        max: 100,
        axisLine: {
          lineStyle: {
            color: 'rgba(168, 85, 247, 0.3)'
          }
        },
        axisLabel: {
          color: '#7aa2c7',
          fontSize: 10,
          formatter: '{value}%'
        },
        splitLine: {
          lineStyle: {
            color: 'rgba(0, 212, 255, 0.1)'
          }
        }
      },
      {
        type: 'value',
        name: '订单数',
        axisLine: {
          lineStyle: {
            color: 'rgba(0, 212, 255, 0.3)'
          }
        },
        axisLabel: {
          color: '#7aa2c7',
          fontSize: 10
        },
        splitLine: {
          show: false
        }
      }
    ],
    series: [
      {
        name: '转化率',
        type: 'line',
        smooth: true,
        data: [],
        yAxisIndex: 0,
        lineStyle: {
          width: 3,
          color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
            { offset: 0, color: '#a855f7' },
            { offset: 1, color: '#ec4899' }
          ])
        },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(168, 85, 247, 0.3)' },
            { offset: 1, color: 'rgba(168, 85, 247, 0.05)' }
          ])
        },
        itemStyle: {
          color: '#a855f7'
        },
        showSymbol: false
      },
      {
        name: '已支付',
        type: 'bar',
        data: [],
        yAxisIndex: 1,
        barWidth: '30%',
        itemStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: '#22c55e' },
            { offset: 1, color: 'rgba(34, 197, 94, 0.3)' }
          ]),
          borderRadius: [4, 4, 0, 0]
        }
      },
      {
        name: '总订单',
        type: 'bar',
        data: [],
        yAxisIndex: 1,
        barWidth: '30%',
        itemStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: '#00d4ff' },
            { offset: 1, color: 'rgba(0, 212, 255, 0.3)' }
          ]),
          borderRadius: [4, 4, 0, 0]
        }
      }
    ]
  }

  chartInstance.setOption(option)
}

const updateChart = () => {
  if (!chartInstance || !props.data.length) return

  const times = props.data.map(item => formatTime(item.minute))
  const convData = props.data.map(item => item.conversion_rate)
  const paidData = props.data.map(item => item.paid_orders)
  const totalData = props.data.map(item => item.total_orders)

  chartInstance.setOption({
    xAxis: {
      data: times
    },
    series: [
      { data: convData },
      { data: paidData },
      { data: totalData }
    ]
  })
}

const handleResize = () => {
  chartInstance && chartInstance.resize()
}

watch(() => props.data, () => {
  updateChart()
}, { deep: true })

onMounted(() => {
  initChart()
  updateChart()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  chartInstance && chartInstance.dispose()
})
</script>

<style scoped>
.chart {
  width: 100%;
  height: 100%;
}
</style>
