# 电商实时数据处理管道

基于 Apache Flink + Kafka + Redis + Vue3 的实时电商数据监控系统。

## 系统架构

```
┌─────────────────┐     ┌─────────────────┐     ┌─────────────────┐
│  订单模拟器     │────▶│     Kafka       │────▶│   Flink SQL     │
│  (Producer)    │     │   (消息队列)    │     │  (实时计算)     │
└─────────────────┘     └─────────────────┘     └─────────────────┘
                                                         │
                                                         ▼
┌─────────────────┐     ┌─────────────────┐     ┌─────────────────┐
│  Vue3 监控大屏  │◀────│   FastAPI 网关  │◀────│     Redis       │
│  (ECharts)      │     │   (数据接口)    │     │   (结果存储)    │
└─────────────────┘     └─────────────────┘     └─────────────────┘
```

## 技术栈

- **消息队列**: Apache Kafka 3.6
- **流计算引擎**: Apache Flink 1.18 (Flink SQL)
- **结果存储**: Redis 7.2
- **API 网关**: FastAPI + Python 3.10
- **前端**: Vue 3 + Vite + ECharts 5
- **部署**: Docker Compose

## 项目结构

```
o28/
├── docker-compose.yml          # Docker 编排配置
├── config.json                 # 全局配置文件
├── README.md                   # 项目说明文档
├── kafka-producer/             # Kafka 订单模拟器
│   ├── requirements.txt
│   ├── main.py
│   └── src/
│       ├── order_generator.py  # 订单生成器
│       └── kafka_producer.py   # 高并发生产者
├── flink-job/                  # Flink 实时计算作业
│   ├── pom.xml
│   ├── jobs/                   # Jar 包目录
│   └── src/main/java/com/realtime/
│       ├── EcommerceRealtimeJob.java
│       ├── RedisSink.java
│       └── RedisMappers.java
├── redis/                      # Redis API 网关
│   ├── requirements.txt
│   ├── api_gateway.py          # FastAPI 服务
│   └── redis_schema.md         # Redis 存储设计
├── dashboard/                  # Vue3 监控大屏
│   ├── package.json
│   ├── vite.config.js
│   ├── index.html
│   └── src/
│       ├── main.js
│       ├── App.vue
│       ├── api.js
│       ├── style.css
│       ├── mapData.js
│       └── components/
│           ├── GmvTrend.vue
│           ├── ConversionTrend.vue
│           ├── ChinaMap.vue
│           ├── ProvinceRank.vue
│           └── CategoryRank.vue
└── scripts/                    # 启动脚本
    ├── start-infra.ps1
    ├── start-producer.ps1
    ├── build-flink-job.ps1
    ├── submit-flink-job.ps1
    ├── start-api.ps1
    ├── start-dashboard.ps1
    └── stop-all.ps1
```

## 核心功能

### 1. Kafka 订单模拟器
- 生成高并发电商订单流（JSON 格式）
- 支持 100+ TPS 的发送速率
- 多线程生产，支持分区路由
- 内置异常数据注入（用于 Flink 清洗验证）
- 订单数据包含：订单ID、用户ID、商品品类、金额、省份、支付状态等

### 2. Flink SQL 实时计算
#### 数据清洗
- 过滤无效订单（金额 <= 0、省份为空、时间戳无效等）
- 数据格式校验和规范化
- 异常数据自动剔除

#### 实时计算指标
- **分钟级 GMV**: 每分钟的支付金额总和
- **订单转化率**: 支付订单数 / 总订单数 * 100%
- **省份销售统计**: 按省份分组的销售额和订单数
- **品类销售统计**: 按商品品类分组的销售额和订单数
- **5秒实时统计**: 近5秒的 GMV 和订单数

### 3. Redis 存储设计
| Key 模式 | 类型 | 说明 | TTL |
|---------|------|------|-----|
| `gmv:minute` | Hash | 分钟级 GMV 数据 | 24h |
| `conversion:minute` | Hash | 分钟级转化率数据 | 24h |
| `province:minute:{yyyyMMddHHmm}` | Hash | 省份分钟销售 | 2h |
| `category:minute:{yyyyMMddHHmm}` | Hash | 品类分钟销售 | 2h |
| `realtime:stats` | String | 5秒实时统计 | 1h |

### 4. API 接口
- `GET /api/health` - 健康检查
- `GET /api/realtime/stats` - 实时统计数据
- `GET /api/gmv/trend?minutes=60` - GMV 趋势
- `GET /api/conversion/trend?minutes=60` - 转化率趋势
- `GET /api/province/rank?minutes=5` - 省份销售排行
- `GET /api/category/rank?minutes=5` - 品类销售排行
- `GET /api/dashboard` - 大屏全量数据

### 5. 前端监控大屏
- **实时统计卡片**: 今日 GMV、订单数、转化率、近5秒 GMV
- **GMV 趋势图**: 近60分钟 GMV 和订单数双轴曲线
- **转化率趋势图**: 近60分钟转化率曲线 + 柱状图
- **中国销售地图**: 省份热力图 + 飞线动画 + 涟漪效果
- **省份销售排行**: TOP10 省份销售额排行
- **品类销售排行**: TOP10 品类销售额排行
- 数据每 5 秒自动刷新

## 快速开始

### 环境要求
- Docker Desktop 4.0+
- JDK 11+ (用于编译 Flink Job)
- Maven 3.8+
- Python 3.10+
- Node.js 18+

### 启动步骤

**1. 启动基础设施 (Kafka, Redis, Flink)**
```powershell
scripts/start-infra.ps1
```

**2. 构建 Flink Job**
```powershell
scripts/build-flink-job.ps1
```

**3. 提交 Flink Job**
```powershell
scripts/submit-flink-job.ps1
```

**4. 启动 API 网关 (新开终端)**
```powershell
scripts/start-api.ps1
```

**5. 启动订单模拟器 (新开终端)**
```powershell
scripts/start-producer.ps1
```

**6. 启动前端大屏 (新开终端)**
```powershell
scripts/start-dashboard.ps1
```

### 访问地址
- 前端大屏: http://localhost:5173
- Flink UI: http://localhost:8081
- Kafka UI: http://localhost:8080
- Redis Insight: http://localhost:5540
- API 文档: http://localhost:8000/docs

### 停止服务
```powershell
scripts/stop-all.ps1
```

## 订单数据格式

```json
{
  "order_id": "ORD2026053000000001",
  "user_id": 12345,
  "product_id": 67890,
  "category": "手机数码",
  "product_name": "旗舰手机数码商品",
  "price": 3999.00,
  "quantity": 1,
  "amount": 3999.00,
  "province": "广东",
  "city": "深圳",
  "status": "paid",
  "pay_method": "alipay",
  "create_time": 1748586600000,
  "pay_time": 1748586620000,
  "is_valid": true
}
```

## Flink SQL 核心逻辑

### 1. 创建 Kafka 源表
```sql
CREATE TABLE kafka_orders (
    order_id STRING,
    user_id BIGINT,
    ...
    ts AS TO_TIMESTAMP_LTZ(create_time, 3),
    WATERMARK FOR ts AS ts - INTERVAL '5' SECOND
) WITH (
    'connector' = 'kafka',
    'topic' = 'ecommerce_orders',
    'format' = 'json'
)
```

### 2. 数据清洗视图
```sql
CREATE TEMPORARY VIEW cleaned_orders AS
SELECT * FROM kafka_orders
WHERE is_valid = true
  AND amount > 0
  AND price > 0
  AND province IS NOT NULL
  AND create_time > 0
```

### 3. 分钟级 GMV 计算
```sql
SELECT
    window_start,
    SUM(amount) AS gmv,
    COUNT(DISTINCT order_id) AS order_count
FROM TABLE(
    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)
)
WHERE status = 'paid'
GROUP BY window_start, window_end
```

### 4. 转化率计算
```sql
SELECT
    window_start,
    COUNT(DISTINCT CASE WHEN status = 'paid' THEN order_id END) AS paid_orders,
    COUNT(DISTINCT order_id) AS total_orders,
    ROUND(paid_orders * 100.0 / total_orders, 2) AS conversion_rate
FROM TABLE(
    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)
)
GROUP BY window_start, window_end
```

## 性能调优建议

1. **Kafka 分区数**: 建议设置为 Flink 并行度的整数倍（当前 6 分区）
2. **Flink 并行度**: 根据 TaskManager 数量调整（当前 2）
3. **Checkpoint**: 已启用 Exactly-Once，间隔 60 秒
4. **Kafka Producer**: 启用 Snappy 压缩，批量发送
5. **Redis 连接池**: 配置合理的最大连接数和超时时间

## 扩展功能建议

1. 添加更多维度的统计（城市、用户画像等）
2. 接入实时告警（异常波动检测）
3. 添加数据大屏的更多图表（品类占比饼图、支付方式分布等）
4. 实现端到端的 Exactly-Once 语义
5. 添加监控指标（Prometheus + Grafana）
6. 实现历史数据归档到数据仓库
