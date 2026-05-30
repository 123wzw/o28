import { createApp } from 'vue'
import App from './App.vue'
import './style.css'
import { registerChinaMap } from './mapData.js'

registerChinaMap()

const app = createApp(App)
app.mount('#app')
