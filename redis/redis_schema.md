# Redis 存储设计 (优化版 - 支持加盐打散)

## 核心优化：Key 加盐打散

在 5万 QPS 场景下，热点 Key（如 `province:minute:202605301430`）会导致单节点 CPU 满载。
通过加盐打散（Salt Sharding），将一个热点 Key 拆分为 N 个子 Key，分散到不同 Slot。

### 加盐策略
- **盐桶数量**: 8 个
- **盐值计算**: `bucket = abs(hash(fieldValue)) % SALT_BUCKETS`
- **Key 格式**: `{baseKey}:s{bucket}`

## Key 设计规范

### 1. 分钟级 GMV 数据 (低频写入，无需加盐)
- **Key**: `gmv:minute`
- **Type**: Hash
- **Field**: `yyyyMMddHHmm`
- **Value**: JSON
  ```json
  {
    "minute": "202605301430",
    "gmv": "125680.50",
    "order_count": "156",
    "product_count": "320",
    "timestamp": 1748586600000
  }
  ```
- **TTL**: 86400 秒

### 2. 分钟级转化率数据 (低频写入，无需加盐)
- **Key**: `conversion:minute`
- **Type**: Hash
- **Field**: `yyyyMMddHHmm`
- **Value**: JSON
- **TTL**: 86400 秒

### 3. 省份销售数据 (热点 Key - 已加盐打散)
- **原始 Key**: `province:minute:{yyyyMMddHHmm}`
- **加盐后 Key**: `province:minute:{yyyyMMddHHmm}:s{0-7}`
- **Type**: Hash (每个盐桶一个 Key)
- **Field**: 省份名称
- **Value**: JSON
  ```json
  {
    "province": "广东",
    "sales_amount": "25680.50",
    "order_count": "32",
    "timestamp": 1748586600000
  }
  ```
- **TTL**: 7200 秒
- **读取时聚合**: Pipeline 读取 8 个盐桶，按省份合并 sales_amount 和 order_count

**打散效果**:
| 优化前 | 优化后 |
|--------|--------|
| 1个 Key 承载 31个省份 | 8个 Key 分散承载，每个 ~4个省份 |
| 单 Key 写入 QPS = 总QPS | 单 Key 写入 QPS = 总QPS / 8 |
| 单节点 CPU 满载 | 负载均匀分布 |

### 4. 品类销售数据 (热点 Key - 已加盐打散)
- **原始 Key**: `category:minute:{yyyyMMddHHmm}`
- **加盐后 Key**: `category:minute:{yyyyMMddHHmm}:s{0-7}`
- **Type**: Hash (每个盐桶一个 Key)
- **Field**: 品类名称
- **Value**: JSON
- **TTL**: 7200 秒
- **读取时聚合**: 同省份，Pipeline 读取 8 个盐桶后合并

### 5. 实时统计数据 (低频写入，无需加盐)
- **Key**: `realtime:stats`
- **Type**: String
- **Value**: JSON
- **TTL**: 3600 秒

## Redis 服务端优化

### 内存策略
```
maxmemory 2gb
maxmemory-policy allkeys-lru
```

### I/O 线程 (Redis 6.0+)
```
io-threads 4
io-threads-do-reads yes
```

### 持久化策略
```
save 60 10000
appendonly yes
```

## 客户端连接池优化

| 参数 | 优化前 | 优化后 |
|------|--------|--------|
| maxTotal | 128 | 256 |
| maxIdle | 32 | 64 |
| minIdle | 8 | 16 |
| maxWait | 3000ms | 5000ms |
| testOnBorrow | true | false (性能优化) |
| testWhileIdle | true | true |

## 批量写入 Pipeline 优化

| 指标 | 优化前 | 优化后 |
|------|--------|--------|
| 写入模式 | 逐条写入 | Pipeline 批量写入 |
| 批量大小 | 1 | 500 |
| 刷写间隔 | 无 | 2000ms |
| 重试次数 | 0 | 3 |
| 单次 RTT 开销 | 500次 | 1次 |

## 读取聚合流程

```
1. 构造盐桶 Key 列表: province:minute:202605301430:s0 ... :s7
2. Pipeline 批量 HGETALL
3. 合并结果: 按 province 名称累加 sales_amount 和 order_count
4. 排序返回
```
