import axios from 'axios'

const request = axios.create({
  baseURL: '/api',
  timeout: 5000
})

request.interceptors.response.use(
  response => response.data,
  error => {
    console.error('API Error:', error)
    return Promise.reject(error)
  }
)

export const getRealtimeStats = () => request.get('/realtime/stats')

export const getGmvTrend = (minutes = 60) => request.get('/gmv/trend', { params: { minutes } })

export const getConversionTrend = (minutes = 60) => request.get('/conversion/trend', { params: { minutes } })

export const getProvinceRank = (minutes = 5) => request.get('/province/rank', { params: { minutes } })

export const getCategoryRank = (minutes = 5) => request.get('/category/rank', { params: { minutes } })

export const getDashboardData = () => request.get('/dashboard')

export const getHealth = () => request.get('/health')

export const fetchRiskDashboard = () => request.get('/risk/dashboard')

export const fetchRiskClusters = (type = 'all', minutes = 15) =>
  request.get('/risk/clusters', { params: { cluster_type: type, minutes } })

export const fetchRiskRecent = (limit = 50, riskLevel = 'all') =>
  request.get('/risk/recent', { params: { limit, risk_level: riskLevel } })

export const fetchAnomalyDetail = (orderId) => request.get(`/risk/anomaly/${orderId}`)

export default {
  getRealtimeStats,
  getGmvTrend,
  getConversionTrend,
  getProvinceRank,
  getCategoryRank,
  getDashboardData,
  getHealth,
  fetchRiskDashboard,
  fetchRiskClusters,
  fetchRiskRecent,
  fetchAnomalyDetail
}
