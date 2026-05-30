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
        const data = params[0]
        const orderData = params[1]
        return `
          <div style="padding: 8px;">
            <div style="margin-bottom: 8px; color: #00d4ff;">${data.name}</div>
            <div style="display: flex; justify-content: space-between; gap: 20px;">
              <span style="color: #00d4ff;">● GMV:</span>
              <span style="font-weight: bold; color: #00ff88;">${Number(data.value).toLocaleString()} 元</span>
            </div>
            <div style="display: flex; justify-content: space-between; gap: 20px;">
              <span style="color: #ffa502;">● 订单数:</span>
              <span style="font-weight: bold; color: #ffa502;">${orderData.value} 单</span>
            </div>
          </div>
        `
      }
    },
    legend: {
      data: ['GMV', '订单数'],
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
        name: 'GMV(万元)',
        axisLine: {
          lineStyle: {
            color: 'rgba(0, 212, 255, 0.3)'
          }
        },
        axisLabel: {
          color: '#7aa2c7',
          fontSize: 10,
          formatter: (value) => (value / 10000).toFixed(0)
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
            color: 'rgba(255, 165, 2, 0.3)'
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
        name: 'GMV',
        type: 'line',
        smooth: true,
        data: [],
        yAxisIndex: 0,
        lineStyle: {
          width: 2,
          color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
            { offset: 0, color: '#00d4ff' },
            { offset: 1, color: '#00ff88' }
          ])
        },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(0, 212, 255, 0.4)' },
            { offset: 1, color: 'rgba(0, 212, 255, 0.05)' }
          ])
        },
        itemStyle: {
          color: '#00d4ff'
        },
        showSymbol: false
      },
      {
        name: '订单数',
        type: 'line',
        smooth: true,
        data: [],
        yAxisIndex: 1,
        lineStyle: {
          width: 2,
          color: '#ffa502'
        },
        itemStyle: {
          color: '#ffa502'
        },
        showSymbol: false
      }
    ]
  }

  chartInstance.setOption(option)
}

const updateChart = () => {
  if (!chartInstance || !props.data.length) return

  const times = props.data.map(item => formatTime(item.minute))
  const gmvData = props.data.map(item => item.gmv)
  const orderData = props.data.map(item => item.order_count)

  chartInstance.setOption({
    xAxis: {
      data: times
    },
    series: [
      {
        data: gmvData
      },
      {
        data: orderData
      }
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
