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

const provinceCoords = {
  '北京': [116.46, 39.92],
  '上海': [121.48, 31.22],
  '广东': [113.23, 23.16],
  '江苏': [118.78, 32.04],
  '浙江': [120.19, 30.26],
  '山东': [117.00, 36.65],
  '四川': [104.06, 30.67],
  '河南': [113.65, 34.76],
  '湖北': [114.31, 30.52],
  '湖南': [112.98, 28.19],
  '河北': [114.48, 38.03],
  '福建': [119.30, 26.08],
  '安徽': [117.27, 31.86],
  '辽宁': [123.38, 41.80],
  '陕西': [108.95, 34.27],
  '重庆': [106.54, 29.59],
  '天津': [117.20, 39.13],
  '江西': [115.89, 28.68],
  '广西': [108.33, 22.84],
  '云南': [102.73, 25.04],
  '山西': [112.53, 37.87],
  '贵州': [106.71, 26.57],
  '黑龙江': [126.63, 45.75],
  '吉林': [125.35, 43.88],
  '甘肃': [103.73, 36.03],
  '内蒙古': [111.65, 40.82],
  '新疆': [87.68, 43.77],
  '海南': [110.35, 20.02],
  '宁夏': [106.27, 38.47],
  '青海': [101.78, 36.62],
  '西藏': [91.11, 29.97]
}

const initChart = () => {
  if (!chartRef.value) return

  chartInstance = echarts.init(chartRef.value)

  const option = {
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'item',
      backgroundColor: 'rgba(16, 32, 58, 0.9)',
      borderColor: 'rgba(0, 212, 255, 0.3)',
      textStyle: {
        color: '#fff'
      },
      formatter: (params) => {
        if (params.seriesType === 'effectScatter') {
          return `
            <div style="padding: 8px;">
              <div style="margin-bottom: 8px; color: #00d4ff; font-weight: bold;">${params.name}</div>
              <div style="display: flex; justify-content: space-between; gap: 20px;">
                <span>销售额:</span>
                <span style="font-weight: bold; color: #00ff88;">¥${Number(params.value[2]).toLocaleString()}</span>
              </div>
              <div style="display: flex; justify-content: space-between; gap: 20px;">
                <span>订单数:</span>
                <span style="font-weight: bold; color: #ffa502;">${params.data.orderCount} 单</span>
              </div>
            </div>
          `
        }
        return params.name
      }
    },
    geo: {
      map: 'china',
      roam: false,
      zoom: 1.2,
      label: {
        show: true,
        color: 'rgba(255, 255, 255, 0.6)',
        fontSize: 10
      },
      itemStyle: {
        areaColor: 'rgba(0, 60, 100, 0.3)',
        borderColor: 'rgba(0, 212, 255, 0.4)',
        borderWidth: 1
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(0, 212, 255, 0.3)',
          borderColor: '#00d4ff',
          borderWidth: 2
        },
        label: {
          color: '#fff'
        }
      }
    },
    visualMap: {
      show: true,
      min: 0,
      max: 100000,
      left: 'left',
      top: 'bottom',
      text: ['高', '低'],
      textStyle: {
        color: '#7aa2c7',
        fontSize: 10
      },
      inRange: {
        color: [
          'rgba(0, 80, 150, 0.4)',
          'rgba(0, 150, 200, 0.6)',
          'rgba(0, 212, 255, 0.7)',
          'rgba(0, 255, 136, 0.8)'
        ]
      },
      calculable: true
    },
    series: [
      {
        name: '省份销售额',
        type: 'map',
        geoIndex: 0,
        data: []
      },
      {
        name: '销售热点',
        type: 'effectScatter',
        coordinateSystem: 'geo',
        data: [],
        symbolSize: (val) => {
          const size = Math.sqrt(val[2] / 1000) * 3
          return Math.max(8, Math.min(size, 30))
        },
        rippleEffect: {
          brushType: 'stroke',
          scale: 3,
          period: 3
        },
        itemStyle: {
          color: new echarts.graphic.RadialGradient(0.5, 0.5, 0.5, [
            { offset: 0, color: '#00ff88' },
            { offset: 0.5, color: '#00d4ff' },
            { offset: 1, color: 'rgba(0, 212, 255, 0.3)' }
          ]),
          shadowBlur: 10,
          shadowColor: '#00d4ff'
        },
        label: {
          show: true,
          position: 'right',
          formatter: '{b}',
          color: '#fff',
          fontSize: 11
        },
        zlevel: 2
      },
      {
        name: '飞线动画',
        type: 'lines',
        coordinateSystem: 'geo',
        zlevel: 1,
        effect: {
          show: true,
          period: 4,
          trailLength: 0.3,
          symbol: 'arrow',
          symbolSize: 6,
          color: '#00ff88'
        },
        lineStyle: {
          type: 'solid',
          color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
            { offset: 0, color: 'rgba(0, 255, 136, 0.8)' },
            { offset: 1, color: 'rgba(0, 212, 255, 0.3)' }
          ]),
          width: 1,
          opacity: 0.6,
          curveness: 0.2
        },
        data: []
      }
    ]
  }

  chartInstance.setOption(option)
}

const generateFlyLines = (scatterData) => {
  if (!scatterData.length) return []
  
  const center = [116.46, 39.92]
  const lines = []
  
  scatterData.slice(0, 8).forEach(item => {
    lines.push({
      fromName: '全国',
      toName: item.name,
      coords: [center, [item.value[0], item.value[1]]]
    })
  })
  
  return lines
}

const updateChart = () => {
  if (!chartInstance || !props.data.length) return

  const mapData = props.data.map(item => ({
    name: item.province,
    value: item.sales_amount
  }))

  const scatterData = props.data
    .filter(item => provinceCoords[item.province])
    .map(item => ({
      name: item.province,
      value: [
        provinceCoords[item.province][0],
        provinceCoords[item.province][1],
        item.sales_amount
      ],
      orderCount: item.order_count
    }))

  const flyLines = generateFlyLines(scatterData)

  chartInstance.setOption({
    visualMap: {
      max: Math.max(...props.data.map(d => d.sales_amount), 100000)
    },
    series: [
      { data: mapData },
      { data: scatterData },
      { data: flyLines }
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
