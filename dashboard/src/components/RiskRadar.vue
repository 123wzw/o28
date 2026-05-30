<template>
  <div class="risk-radar-panel">
    <div class="panel-header">
      <h3><span class="icon">🛡️</span> 风控雷达</h3>
      <div class="header-stats">
        <span class="stat-item">
          <span class="label">异常总数</span>
          <span class="value warning">{{ totalAnomalies }}</span>
        </span>
        <span class="stat-item">
          <span class="label">高风险</span>
          <span class="value danger">{{ highRiskCount }}</span>
        </span>
        <span class="stat-item">
          <span class="label">平均异常分</span>
          <span class="value">{{ (avgAnomalyScore * 100).toFixed(1) }}%</span>
        </span>
      </div>
    </div>

    <div class="radar-content">
      <div class="radar-chart-section">
        <div ref="radarChart" class="radar-chart"></div>
        <div class="risk-legend">
          <span v-for="(count, level) in riskDistribution" :key="level"
                :class="['legend-item', getLevelClass(level)]">
            {{ level }}: {{ count }}
          </span>
        </div>
      </div>

      <div class="clusters-section">
        <div class="cluster-tabs">
          <button :class="['tab-btn', activeClusterTab === 'ip' ? 'active' : '']"
                  @click="activeClusterTab = 'ip'">
            IP 聚集
          </button>
          <button :class="['tab-btn', activeClusterTab === 'device' ? 'active' : '']"
                  @click="activeClusterTab = 'device'">
            设备指纹
          </button>
        </div>
        <div class="cluster-list">
          <div v-for="cluster in currentClusters" :key="cluster.cluster_key"
               :class="['cluster-item', getClusterRiskClass(cluster.count)]"
               @click="drillDownCluster(cluster)">
            <div class="cluster-header">
              <span class="cluster-key">{{ cluster.cluster_key }}</span>
              <span :class="['cluster-badge', getClusterBadgeClass(cluster.count)]">
                {{ cluster.count }}次
              </span>
            </div>
            <div class="cluster-progress">
              <div class="progress-bar" :style="{ width: Math.min(100, cluster.count * 5) + '%' }"></div>
            </div>
          </div>
          <div v-if="currentClusters.length === 0" class="empty-state">
            暂无异常聚集
          </div>
        </div>
      </div>
    </div>

    <div class="recent-anomalies">
      <h4>最近异常订单</h4>
      <div class="anomaly-table">
        <table>
          <thead>
            <tr>
              <th>订单号</th>
              <th>异常分</th>
              <th>风险等级</th>
              <th>IP</th>
              <th>设备</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="anomaly in recentAnomalies" :key="anomaly.order_id"
                :class="getRowClass(anomaly.risk_level)">
              <td class="order-id">{{ anomaly.order_id }}</td>
              <td>
                <div class="score-bar">
                  <div class="score-fill" :style="{ width: (anomaly.anomaly_score * 100) + '%',
                    background: getScoreColor(anomaly.anomaly_score) }"></div>
                  <span class="score-text">{{ (anomaly.anomaly_score * 100).toFixed(1) }}%</span>
                </div>
              </td>
              <td>
                <span :class="['risk-badge', getLevelClass(anomaly.risk_level)]">
                  {{ anomaly.risk_level }}
                </span>
              </td>
              <td class="mono">{{ anomaly.ip }}</td>
              <td class="mono small">{{ anomaly.device_id?.slice(0, 8) }}...</td>
              <td>
                <button class="detail-btn" @click="showDetail(anomaly)">详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div v-if="showDetailModal" class="modal-overlay" @click.self="showDetailModal = false">
      <div class="detail-modal">
        <div class="modal-header">
          <h3>异常详情分析</h3>
          <button class="close-btn" @click="showDetailModal = false">×</button>
        </div>
        <div v-if="selectedAnomaly" class="modal-content">
          <div class="detail-section">
            <h4>基础信息</h4>
            <div class="detail-grid">
              <div class="detail-item">
                <span class="label">订单号</span>
                <span class="value">{{ selectedAnomaly.order_id }}</span>
              </div>
              <div class="detail-item">
                <span class="label">用户ID</span>
                <span class="value">{{ selectedAnomaly.user_id }}</span>
              </div>
              <div class="detail-item">
                <span class="label">异常分数</span>
                <span class="value danger">{{ (selectedAnomaly.anomaly_score * 100).toFixed(2) }}%</span>
              </div>
              <div class="detail-item">
                <span class="label">风险等级</span>
                <span :class="['value', getLevelClass(selectedAnomaly.risk_level)]">
                  {{ selectedAnomaly.risk_level }}
                </span>
              </div>
            </div>
          </div>

          <div class="detail-section">
            <h4>异常原因</h4>
            <div class="reasons-list">
              <div v-for="(reason, idx) in selectedAnomaly.risk_reasons" :key="idx"
                   class="reason-item">
                <span class="reason-icon">⚠️</span>
                {{ reason }}
              </div>
            </div>
          </div>

          <div class="detail-section">
            <h4>特征维度分析</h4>
            <div ref="featureChart" class="feature-chart"></div>
          </div>

          <div class="detail-section">
            <h4>聚集信息</h4>
            <div class="detail-grid">
              <div class="detail-item">
                <span class="label">IP 地址</span>
                <span class="value mono">{{ selectedAnomaly.ip }}</span>
              </div>
              <div class="detail-item">
                <span class="label">IP 聚集次数</span>
                <span class="value warning">{{ selectedAnomaly.ip_frequency }} 次/小时</span>
              </div>
              <div class="detail-item">
                <span class="label">设备ID</span>
                <span class="value mono">{{ selectedAnomaly.device_id }}</span>
              </div>
              <div class="detail-item">
                <span class="label">设备聚集次数</span>
                <span class="value warning">{{ selectedAnomaly.device_frequency }} 次/小时</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import * as echarts from 'echarts'
import { fetchRiskDashboard, fetchRiskClusters } from '../api'

export default {
  name: 'RiskRadar',
  data() {
    return {
      totalAnomalies: 0,
      highRiskCount: 0,
      avgAnomalyScore: 0,
      riskDistribution: {},
      riskLevelTrend: [],
      ipClusters: [],
      deviceClusters: [],
      recentAnomalies: [],
      activeClusterTab: 'ip',
      showDetailModal: false,
      selectedAnomaly: null,
      radarChart: null,
      featureChart: null
    }
  },
  computed: {
    currentClusters() {
      return this.activeClusterTab === 'ip' ? this.ipClusters : this.deviceClusters
    }
  },
  mounted() {
    this.initRadarChart()
    this.loadData()
    this.timer = setInterval(() => this.loadData(), 5000)
  },
  beforeUnmount() {
    if (this.timer) clearInterval(this.timer)
    if (this.radarChart) this.radarChart.dispose()
    if (this.featureChart) this.featureChart.dispose()
  },
  methods: {
    async loadData() {
      try {
        const data = await fetchRiskDashboard()
        this.totalAnomalies = data.total_anomalies
        this.highRiskCount = data.high_risk_count
        this.avgAnomalyScore = data.avg_anomaly_score
        this.riskDistribution = data.risk_distribution
        this.riskLevelTrend = data.risk_level_trend
        this.ipClusters = data.top_ip_clusters
        this.deviceClusters = data.top_device_clusters
        this.recentAnomalies = data.recent_anomalies
        this.updateRadarChart()
      } catch (e) {
        console.error('Load risk data failed:', e)
      }
    },

    initRadarChart() {
      this.radarChart = echarts.init(this.$refs.radarChart)
      this.updateRadarChart()
      window.addEventListener('resize', () => this.radarChart?.resize())
    },

    updateRadarChart() {
      if (!this.radarChart || this.riskLevelTrend.length === 0) return

      const option = {
        tooltip: {
          trigger: 'axis',
          axisPointer: { type: 'shadow' }
        },
        grid: {
          left: '10%',
          right: '10%',
          top: '10%',
          bottom: '15%'
        },
        xAxis: {
          type: 'category',
          data: this.riskLevelTrend.map(d => d.minute.slice(-4)),
          axisLabel: { fontSize: 10, color: '#666' },
          axisLine: { lineStyle: { color: '#eee' } }
        },
        yAxis: {
          type: 'value',
          name: '异常数',
          axisLabel: { fontSize: 10, color: '#666' },
          axisLine: { lineStyle: { color: '#eee' } },
          splitLine: { lineStyle: { color: '#f5f5f5' } }
        },
        series: [{
          type: 'bar',
          data: this.riskLevelTrend.map(d => d.anomaly_count),
          itemStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: '#ff6b6b' },
              { offset: 1, color: '#ffa502' }
            ]),
            borderRadius: [4, 4, 0, 0]
          },
          barWidth: '60%'
        }]
      }
      this.radarChart.setOption(option)
    },

    initFeatureChart() {
      this.$nextTick(() => {
        if (this.$refs.featureChart && this.selectedAnomaly) {
          this.featureChart = echarts.init(this.$refs.featureChart)
          const features = this.selectedAnomaly.feature_scores || {}
          const featureNames = {
            amount_zscore: '金额偏离',
            quantity_zscore: '数量异常',
            pay_interval_zscore: '支付间隔',
            register_days_score: '新账号风险',
            history_order_score: '历史订单',
            user_level_score: '用户等级',
            price_deviation_score: '价格偏离'
          }

          const option = {
            tooltip: {},
            grid: {
              left: '20%',
              right: '10%',
              top: '10%',
              bottom: '10%'
            },
            xAxis: {
              type: 'value',
              max: 1,
              axisLabel: { fontSize: 10, color: '#666' }
            },
            yAxis: {
              type: 'category',
              data: Object.keys(features).map(k => featureNames[k] || k).reverse(),
              axisLabel: { fontSize: 11, color: '#666' }
            },
            series: [{
              type: 'bar',
              data: Object.values(features).reverse(),
              itemStyle: {
                color: params => {
                  const v = params.value
                  return v > 0.7 ? '#ff4757' : v > 0.4 ? '#ffa502' : '#2ed573'
                },
                borderRadius: [0, 4, 4, 0]
              },
              barWidth: '60%'
            }]
          }
          this.featureChart.setOption(option)
          window.addEventListener('resize', () => this.featureChart?.resize())
        }
      })
    },

    getLevelClass(level) {
      const map = {
        '正常': 'level-normal',
        '低风险': 'level-low',
        '中风险': 'level-medium',
        '高风险': 'level-high',
        '极高风险': 'level-critical'
      }
      return map[level] || 'level-normal'
    },

    getClusterRiskClass(count) {
      if (count >= 15) return 'risk-high'
      if (count >= 8) return 'risk-medium'
      return 'risk-low'
    },

    getClusterBadgeClass(count) {
      if (count >= 15) return 'badge-critical'
      if (count >= 8) return 'badge-warning'
      return 'badge-info'
    },

    getScoreColor(score) {
      if (score > 0.7) return '#ff4757'
      if (score > 0.4) return '#ffa502'
      return '#2ed573'
    },

    getRowClass(level) {
      const map = {
        '高风险': 'row-danger',
        '极高风险': 'row-danger',
        '中风险': 'row-warning'
      }
      return map[level] || ''
    },

    drillDownCluster(cluster) {
      console.log('Drill down cluster:', cluster)
    },

    showDetail(anomaly) {
      this.selectedAnomaly = anomaly
      this.showDetailModal = true
      this.$nextTick(() => {
        this.initFeatureChart()
      })
    }
  }
}
</script>

<style scoped>
.risk-radar-panel {
  background: linear-gradient(135deg, #1e1e2f 0%, #2a2a40 100%);
  border-radius: 12px;
  padding: 20px;
  color: #fff;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
  padding-bottom: 15px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.panel-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.icon {
  margin-right: 8px;
}

.header-stats {
  display: flex;
  gap: 24px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}

.stat-item .label {
  font-size: 12px;
  color: #8b8b9e;
  margin-bottom: 4px;
}

.stat-item .value {
  font-size: 20px;
  font-weight: 700;
}

.stat-item .value.warning { color: #ffa502; }
.stat-item .value.danger { color: #ff4757; }

.radar-content {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
  margin-bottom: 20px;
}

.radar-chart-section {
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
  padding: 15px;
}

.radar-chart {
  height: 200px;
  width: 100%;
}

.risk-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 10px;
  justify-content: center;
}

.legend-item {
  padding: 4px 12px;
  border-radius: 12px;
  font-size: 12px;
}

.legend-item.level-normal { background: rgba(46, 213, 115, 0.2); color: #2ed573; }
.legend-item.level-low { background: rgba(46, 213, 115, 0.2); color: #2ed573; }
.legend-item.level-medium { background: rgba(255, 165, 2, 0.2); color: #ffa502; }
.legend-item.level-high { background: rgba(255, 71, 87, 0.2); color: #ff4757; }
.legend-item.level-critical { background: rgba(255, 71, 87, 0.3); color: #ff4757; }

.clusters-section {
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
  padding: 15px;
}

.cluster-tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.tab-btn {
  flex: 1;
  padding: 8px 16px;
  border: none;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.05);
  color: #8b8b9e;
  cursor: pointer;
  transition: all 0.3s;
}

.tab-btn.active {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: #fff;
}

.cluster-list {
  max-height: 180px;
  overflow-y: auto;
}

.cluster-item {
  padding: 10px 12px;
  border-radius: 6px;
  margin-bottom: 8px;
  cursor: pointer;
  transition: transform 0.2s;
}

.cluster-item:hover {
  transform: translateX(4px);
}

.cluster-item.risk-high { background: rgba(255, 71, 87, 0.15); border-left: 3px solid #ff4757; }
.cluster-item.risk-medium { background: rgba(255, 165, 2, 0.15); border-left: 3px solid #ffa502; }
.cluster-item.risk-low { background: rgba(46, 213, 115, 0.1); border-left: 3px solid #2ed573; }

.cluster-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.cluster-key {
  font-family: monospace;
  font-size: 12px;
  color: #ddd;
}

.cluster-badge {
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 11px;
  font-weight: 600;
}

.cluster-badge.badge-critical { background: #ff4757; color: #fff; }
.cluster-badge.badge-warning { background: #ffa502; color: #fff; }
.cluster-badge.badge-info { background: #2ed573; color: #fff; }

.cluster-progress {
  height: 4px;
  background: rgba(255, 255, 255, 0.1);
  border-radius: 2px;
  overflow: hidden;
}

.progress-bar {
  height: 100%;
  background: linear-gradient(90deg, #667eea, #764ba2);
  transition: width 0.5s;
}

.empty-state {
  text-align: center;
  padding: 20px;
  color: #666;
  font-size: 13px;
}

.recent-anomalies {
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
  padding: 15px;
}

.recent-anomalies h4 {
  margin: 0 0 12px 0;
  font-size: 14px;
  color: #aaa;
}

.anomaly-table {
  overflow-x: auto;
}

.anomaly-table table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

.anomaly-table th,
.anomaly-table td {
  padding: 10px 8px;
  text-align: left;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
}

.anomaly-table th {
  color: #8b8b9e;
  font-weight: 500;
}

.anomaly-table tr.row-danger { background: rgba(255, 71, 87, 0.08); }
.anomaly-table tr.row-warning { background: rgba(255, 165, 2, 0.08); }

.order-id {
  font-family: monospace;
  color: #667eea;
}

.mono {
  font-family: monospace;
  font-size: 11px;
}

.mono.small {
  font-size: 10px;
}

.score-bar {
  position: relative;
  width: 80px;
  height: 20px;
  background: rgba(255, 255, 255, 0.1);
  border-radius: 10px;
  overflow: hidden;
}

.score-fill {
  height: 100%;
  transition: width 0.5s;
}

.score-text {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  font-size: 10px;
  font-weight: 600;
  color: #fff;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.5);
}

.risk-badge {
  padding: 3px 8px;
  border-radius: 10px;
  font-size: 11px;
  font-weight: 600;
}

.risk-badge.level-normal { background: rgba(46, 213, 115, 0.3); color: #2ed573; }
.risk-badge.level-low { background: rgba(46, 213, 115, 0.3); color: #2ed573; }
.risk-badge.level-medium { background: rgba(255, 165, 2, 0.3); color: #ffa502; }
.risk-badge.level-high { background: rgba(255, 71, 87, 0.3); color: #ff4757; }
.risk-badge.level-critical { background: rgba(255, 71, 87, 0.5); color: #ff4757; }

.detail-btn {
  padding: 4px 10px;
  border: none;
  border-radius: 4px;
  background: rgba(102, 126, 234, 0.3);
  color: #667eea;
  cursor: pointer;
  font-size: 11px;
  transition: all 0.3s;
}

.detail-btn:hover {
  background: #667eea;
  color: #fff;
}

.modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.7);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
}

.detail-modal {
  background: #1e1e2f;
  border-radius: 12px;
  width: 90%;
  max-width: 700px;
  max-height: 85vh;
  overflow-y: auto;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.modal-header h3 {
  margin: 0;
  font-size: 18px;
}

.close-btn {
  background: none;
  border: none;
  color: #8b8b9e;
  font-size: 24px;
  cursor: pointer;
}

.modal-content {
  padding: 20px;
}

.detail-section {
  margin-bottom: 24px;
}

.detail-section h4 {
  margin: 0 0 12px 0;
  font-size: 14px;
  color: #aaa;
  padding-bottom: 8px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.detail-item .label {
  font-size: 11px;
  color: #666;
}

.detail-item .value {
  font-size: 14px;
  font-weight: 500;
}

.detail-item .value.danger { color: #ff4757; }
.detail-item .value.warning { color: #ffa502; }

.reasons-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.reason-item {
  padding: 10px 14px;
  background: rgba(255, 165, 2, 0.1);
  border-radius: 6px;
  border-left: 3px solid #ffa502;
  font-size: 13px;
}

.reason-icon {
  margin-right: 8px;
}

.feature-chart {
  height: 240px;
  width: 100%;
}

.cluster-list::-webkit-scrollbar,
.anomaly-table::-webkit-scrollbar,
.detail-modal::-webkit-scrollbar {
  width: 6px;
}

.cluster-list::-webkit-scrollbar-track,
.anomaly-table::-webkit-scrollbar-track,
.detail-modal::-webkit-scrollbar-track {
  background: rgba(255, 255, 255, 0.05);
  border-radius: 3px;
}

.cluster-list::-webkit-scrollbar-thumb,
.anomaly-table::-webkit-scrollbar-thumb,
.detail-modal::-webkit-scrollbar-thumb {
  background: rgba(255, 255, 255, 0.2);
  border-radius: 3px;
}
</style>
