import json
import time
from datetime import datetime, timedelta
from typing import Dict, List, Optional
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import redis
from pydantic import BaseModel
import hashlib

app = FastAPI(title="电商实时数据 API", version="2.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

redis_pool = redis.ConnectionPool(
    host="localhost",
    port=6379,
    db=0,
    decode_responses=True,
    max_connections=64,
    socket_timeout=5,
    socket_connect_timeout=3,
    retry_on_timeout=True,
    socket_keepalive=True,
    health_check_interval=30
)

redis_client = redis.Redis(connection_pool=redis_pool)

SALT_BUCKETS = 8


class GmvData(BaseModel):
    minute: str
    gmv: float
    order_count: int
    product_count: int
    timestamp: int


class ConversionData(BaseModel):
    minute: str
    paid_orders: int
    total_orders: int
    conversion_rate: float
    timestamp: int


class ProvinceData(BaseModel):
    province: str
    sales_amount: float
    order_count: int
    timestamp: int


class CategoryData(BaseModel):
    category: str
    sales_amount: float
    order_count: int
    timestamp: int


class RealtimeStats(BaseModel):
    last_5s_gmv: float
    last_5s_orders: int
    timestamp: int


class RiskAnomalyData(BaseModel):
    order_id: str
    user_id: int
    anomaly_score: float
    is_anomaly: bool
    risk_level: str
    risk_reasons: List[str]
    feature_scores: Dict[str, float]
    ip_frequency: int
    device_frequency: int
    ip: str
    device_id: str
    detect_time: int
    province: str
    category: str
    amount: float


class RiskClusterData(BaseModel):
    cluster_type: str
    cluster_key: str
    count: int
    window: str
    timestamp: int


class RiskStatsData(BaseModel):
    window: str
    risk_level: str
    order_count: int
    avg_score: float
    high_risk_count: int
    timestamp: int


class RiskDashboardData(BaseModel):
    total_anomalies: int
    high_risk_count: int
    avg_anomaly_score: float
    top_ip_clusters: List[Dict]
    top_device_clusters: List[Dict]
    recent_anomalies: List[Dict]
    risk_distribution: Dict[str, int]
    risk_level_trend: List[Dict]


class DashboardData(BaseModel):
    realtime_stats: RealtimeStats
    gmv_trend: List[Dict]
    conversion_trend: List[Dict]
    province_rank: List[Dict]
    category_rank: List[Dict]
    total_gmv_today: float
    total_orders_today: int
    avg_conversion_rate: float
    risk_summary: Optional[Dict]


def get_current_minute_key() -> str:
    return datetime.now().strftime("%Y%m%d%H%M")


def parse_json_safe(json_str: Optional[str]) -> Dict:
    if not json_str:
        return {}
    try:
        return json.loads(json_str)
    except (json.JSONDecodeError, TypeError):
        return {}


def get_minute_keys(minutes: int = 60) -> List[str]:
    now = datetime.now()
    keys = []
    for i in range(minutes):
        dt = now - timedelta(minutes=i)
        keys.append(dt.strftime("%Y%m%d%H%M"))
    return keys


def get_salted_keys(base_key: str) -> List[str]:
    return [f"{base_key}:s{i}" for i in range(SALT_BUCKETS)]


def aggregate_salted_hash(base_key: str) -> Dict[str, Dict]:
    salted_keys = get_salted_keys(base_key)
    result = {}

    pipe = redis_client.pipeline(transaction=False)
    for key in salted_keys:
        pipe.hgetall(key)
    responses = pipe.execute()

    for data_map in responses:
        for field, data_str in data_map.items():
            data = parse_json_safe(data_str)
            if not data:
                continue
            if field not in result:
                result[field] = {
                    "sales_amount": 0,
                    "order_count": 0
                }
            result[field]["sales_amount"] += float(data.get("sales_amount", 0))
            result[field]["order_count"] += int(data.get("order_count", 0))

    return result


@app.get("/api/health")
async def health_check():
    try:
        redis_client.ping()
        return {"status": "healthy", "redis": "connected", "version": "2.0-salted"}
    except Exception as e:
        return {"status": "unhealthy", "redis": f"error: {str(e)}"}


@app.get("/api/realtime/stats", response_model=RealtimeStats)
async def get_realtime_stats():
    data = parse_json_safe(redis_client.get("realtime:stats"))
    if not data:
        return RealtimeStats(last_5s_gmv=0, last_5s_orders=0, timestamp=int(time.time() * 1000))

    return RealtimeStats(
        last_5s_gmv=float(data.get("last_5s_gmv", 0)),
        last_5s_orders=int(data.get("last_5s_orders", 0)),
        timestamp=int(data.get("timestamp", time.time() * 1000))
    )


@app.get("/api/gmv/trend")
async def get_gmv_trend(minutes: int = 60):
    minute_keys = get_minute_keys(minutes)

    pipe = redis_client.pipeline(transaction=False)
    for mk in minute_keys:
        pipe.hget("gmv:minute", mk)
    gmv_data = pipe.execute()

    result = []
    for minute_key, data_str in zip(minute_keys, gmv_data):
        data = parse_json_safe(data_str)
        if data:
            result.append({
                "minute": minute_key,
                "gmv": float(data.get("gmv", 0)),
                "order_count": int(data.get("order_count", 0)),
                "product_count": int(data.get("product_count", 0)),
                "timestamp": int(data.get("timestamp", 0))
            })
        else:
            result.append({
                "minute": minute_key,
                "gmv": 0,
                "order_count": 0,
                "product_count": 0,
                "timestamp": 0
            })

    return list(reversed(result))


@app.get("/api/conversion/trend")
async def get_conversion_trend(minutes: int = 60):
    minute_keys = get_minute_keys(minutes)

    pipe = redis_client.pipeline(transaction=False)
    for mk in minute_keys:
        pipe.hget("conversion:minute", mk)
    conv_data = pipe.execute()

    result = []
    for minute_key, data_str in zip(minute_keys, conv_data):
        data = parse_json_safe(data_str)
        if data:
            result.append({
                "minute": minute_key,
                "paid_orders": int(data.get("paid_orders", 0)),
                "total_orders": int(data.get("total_orders", 0)),
                "conversion_rate": float(data.get("conversion_rate", 0)),
                "timestamp": int(data.get("timestamp", 0))
            })
        else:
            result.append({
                "minute": minute_key,
                "paid_orders": 0,
                "total_orders": 0,
                "conversion_rate": 0,
                "timestamp": 0
            })

    return list(reversed(result))


@app.get("/api/province/rank")
async def get_province_rank(minutes: int = 5):
    province_data = {}

    pipe = redis_client.pipeline(transaction=False)
    for i in range(minutes):
        dt = datetime.now() - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        base_key = f"province:minute:{minute_key}"
        for salted_key in get_salted_keys(base_key):
            pipe.hgetall(salted_key)
    responses = pipe.execute()

    for data_map in responses:
        for province, data_str in data_map.items():
            data = parse_json_safe(data_str)
            if province not in province_data:
                province_data[province] = {
                    "province": province,
                    "sales_amount": 0.0,
                    "order_count": 0
                }
            province_data[province]["sales_amount"] += float(data.get("sales_amount", 0))
            province_data[province]["order_count"] += int(data.get("order_count", 0))

    result = sorted(
        province_data.values(),
        key=lambda x: x["sales_amount"],
        reverse=True
    )

    return result


@app.get("/api/category/rank")
async def get_category_rank(minutes: int = 5):
    category_data = {}

    pipe = redis_client.pipeline(transaction=False)
    for i in range(minutes):
        dt = datetime.now() - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        base_key = f"category:minute:{minute_key}"
        for salted_key in get_salted_keys(base_key):
            pipe.hgetall(salted_key)
    responses = pipe.execute()

    for data_map in responses:
        for category, data_str in data_map.items():
            data = parse_json_safe(data_str)
            if category not in category_data:
                category_data[category] = {
                    "category": category,
                    "sales_amount": 0.0,
                    "order_count": 0
                }
            category_data[category]["sales_amount"] += float(data.get("sales_amount", 0))
            category_data[category]["order_count"] += int(data.get("order_count", 0))

    result = sorted(
        category_data.values(),
        key=lambda x: x["sales_amount"],
        reverse=True
    )

    return result


def get_risk_salt_key(order_id: str) -> str:
    bucket = abs(hash(order_id)) % SALT_BUCKETS
    return f"risk:anomaly:s{bucket}"


@app.get("/api/risk/dashboard", response_model=RiskDashboardData)
async def get_risk_dashboard():
    now = datetime.now()
    recent_anomalies = []
    risk_distribution = {
        "正常": 0,
        "低风险": 0,
        "中风险": 0,
        "高风险": 0,
        "极高风险": 0
    }
    total_anomalies = 0
    high_risk_count = 0
    total_score = 0.0

    pipe = redis_client.pipeline(transaction=False)
    for i in range(10):
        dt = now - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        pipe.lrange(f"risk:recent:{minute_key}", 0, 50)
    recent_data = pipe.execute()

    anomaly_ids = set()
    for minute_data in recent_data:
        for data_str in minute_data:
            data = parse_json_safe(data_str)
            if not data or data.get("order_id") in anomaly_ids:
                continue
            anomaly_ids.add(data.get("order_id"))

            risk_level = data.get("risk_level", "正常")
            score = float(data.get("anomaly_score", 0))
            risk_distribution[risk_level] = risk_distribution.get(risk_level, 0) + 1
            total_anomalies += 1
            total_score += score
            if risk_level in ["高风险", "极高风险"]:
                high_risk_count += 1

            recent_anomalies.append({
                "order_id": data.get("order_id"),
                "user_id": data.get("user_id"),
                "anomaly_score": score,
                "risk_level": risk_level,
                "risk_reasons": data.get("risk_reasons", []),
                "ip": data.get("ip"),
                "device_id": data.get("device_id"),
                "ip_frequency": data.get("ip_frequency", 0),
                "device_frequency": data.get("device_frequency", 0),
                "detect_time": data.get("detect_time"),
                "amount": data.get("amount", 0)
            })
            if len(recent_anomalies) >= 100:
                break
        if len(recent_anomalies) >= 100:
            break

    recent_anomalies = sorted(recent_anomalies, key=lambda x: x["anomaly_score"], reverse=True)[:50]

    ip_clusters = []
    device_clusters = []
    pipe = redis_client.pipeline(transaction=False)
    for i in range(5):
        dt = now - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        for j in range(SALT_BUCKETS):
            pipe.hgetall(f"risk:cluster:{minute_key}:s{j}")
    cluster_data = pipe.execute()

    seen_keys = set()
    for data_map in cluster_data:
        for field, data_str in data_map.items():
            data = parse_json_safe(data_str)
            if not data:
                continue
            cluster_type = data.get("cluster_type")
            cluster_key = data.get("cluster_key")
            unique_key = f"{cluster_type}:{cluster_key}"
            if unique_key in seen_keys:
                continue
            seen_keys.add(unique_key)

            count = int(data.get("count", 0))
            cluster_info = {
                "cluster_type": cluster_type,
                "cluster_key": cluster_key,
                "count": count,
                "window": data.get("window"),
                "risk_score": min(1.0, count / 20.0)
            }
            if cluster_type == "ip":
                ip_clusters.append(cluster_info)
            elif cluster_type == "device":
                device_clusters.append(cluster_info)

    ip_clusters = sorted(ip_clusters, key=lambda x: x["count"], reverse=True)[:10]
    device_clusters = sorted(device_clusters, key=lambda x: x["count"], reverse=True)[:10]

    risk_level_trend = []
    for i in range(30):
        dt = now - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        minute_anomalies = 0
        for data_str in recent_data[i] if i < len(recent_data) else []:
            data = parse_json_safe(data_str)
            if data:
                minute_anomalies += 1
        risk_level_trend.append({
            "minute": minute_key,
            "anomaly_count": minute_anomalies
        })
    risk_level_trend = list(reversed(risk_level_trend))

    avg_score = total_score / total_anomalies if total_anomalies > 0 else 0.0

    return {
        "total_anomalies": total_anomalies,
        "high_risk_count": high_risk_count,
        "avg_anomaly_score": round(avg_score, 4),
        "top_ip_clusters": ip_clusters,
        "top_device_clusters": device_clusters,
        "recent_anomalies": recent_anomalies[:20],
        "risk_distribution": risk_distribution,
        "risk_level_trend": risk_level_trend
    }


@app.get("/api/risk/clusters")
async def get_risk_clusters(cluster_type: str = "all", minutes: int = 15):
    clusters = []
    now = datetime.now()

    pipe = redis_client.pipeline(transaction=False)
    for i in range(minutes):
        dt = now - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        for j in range(SALT_BUCKETS):
            pipe.hgetall(f"risk:cluster:{minute_key}:s{j}")
    cluster_data = pipe.execute()

    seen_keys = set()
    for data_map in cluster_data:
        for field, data_str in data_map.items():
            data = parse_json_safe(data_str)
            if not data:
                continue
            c_type = data.get("cluster_type")
            c_key = data.get("cluster_key")
            unique_key = f"{c_type}:{c_key}"
            if unique_key in seen_keys:
                continue
            seen_keys.add(unique_key)

            if cluster_type != "all" and c_type != cluster_type:
                continue

            count = int(data.get("count", 0))
            clusters.append({
                "cluster_type": c_type,
                "cluster_key": c_key,
                "count": count,
                "window": data.get("window"),
                "risk_level": "高风险" if count >= 15 else "中风险" if count >= 8 else "低风险",
                "risk_score": min(1.0, count / 20.0)
            })

    return sorted(clusters, key=lambda x: x["count"], reverse=True)[:50]


@app.get("/api/risk/anomaly/{order_id}")
async def get_anomaly_detail(order_id: str):
    salt_key = get_risk_salt_key(order_id)
    data_str = redis_client.get(salt_key)

    if not data_str:
        for bucket in range(SALT_BUCKETS):
            data_str = redis_client.get(f"risk:anomaly:s{bucket}")
            if data_str:
                data = parse_json_safe(data_str)
                if data and data.get("order_id") == order_id:
                    break
        else:
            raise HTTPException(status_code=404, detail="Anomaly not found")

    data = parse_json_safe(data_str)
    if not data:
        raise HTTPException(status_code=404, detail="Anomaly not found")

    return {
        "order_id": data.get("order_id"),
        "user_id": data.get("user_id"),
        "anomaly_score": float(data.get("anomaly_score", 0)),
        "is_anomaly": data.get("is_anomaly", False),
        "risk_level": data.get("risk_level"),
        "risk_reasons": data.get("risk_reasons", []),
        "feature_scores": data.get("feature_scores", {}),
        "ip_frequency": data.get("ip_frequency", 0),
        "device_frequency": data.get("device_frequency", 0),
        "ip": data.get("ip"),
        "device_id": data.get("device_id"),
        "detect_time": data.get("detect_time"),
        "province": data.get("province"),
        "category": data.get("category"),
        "amount": data.get("amount", 0)
    }


@app.get("/api/risk/recent")
async def get_recent_anomalies(limit: int = 50, risk_level: str = "all"):
    now = datetime.now()
    anomalies = []

    pipe = redis_client.pipeline(transaction=False)
    for i in range(30):
        dt = now - timedelta(minutes=i)
        minute_key = dt.strftime("%Y%m%d%H%M")
        pipe.lrange(f"risk:recent:{minute_key}", 0, limit * 2)
    recent_data = pipe.execute()

    anomaly_ids = set()
    for minute_data in recent_data:
        for data_str in minute_data:
            data = parse_json_safe(data_str)
            if not data or data.get("order_id") in anomaly_ids:
                continue

            if risk_level != "all" and data.get("risk_level") != risk_level:
                continue

            anomaly_ids.add(data.get("order_id"))
            anomalies.append({
                "order_id": data.get("order_id"),
                "user_id": data.get("user_id"),
                "anomaly_score": float(data.get("anomaly_score", 0)),
                "risk_level": data.get("risk_level"),
                "risk_reasons": data.get("risk_reasons", []),
                "ip": data.get("ip"),
                "device_id": data.get("device_id"),
                "ip_frequency": data.get("ip_frequency", 0),
                "device_frequency": data.get("device_frequency", 0),
                "detect_time": data.get("detect_time"),
                "amount": data.get("amount", 0)
            })
            if len(anomalies) >= limit:
                break
        if len(anomalies) >= limit:
            break

    return sorted(anomalies, key=lambda x: x["anomaly_score"], reverse=True)


@app.get("/api/dashboard")
async def get_dashboard_data():
    realtime_stats = await get_realtime_stats()
    gmv_trend = await get_gmv_trend(60)
    conversion_trend = await get_conversion_trend(60)
    province_rank = await get_province_rank(5)
    category_rank = await get_category_rank(5)

    total_gmv_today = sum(item["gmv"] for item in gmv_trend)
    total_orders_today = sum(item["order_count"] for item in gmv_trend)

    valid_conversions = [item["conversion_rate"] for item in conversion_trend if item["conversion_rate"] > 0]
    avg_conversion_rate = sum(valid_conversions) / len(valid_conversions) if valid_conversions else 0

    try:
        risk_data = await get_risk_dashboard()
        risk_summary = {
            "total_anomalies": risk_data["total_anomalies"],
            "high_risk_count": risk_data["high_risk_count"],
            "avg_anomaly_score": risk_data["avg_anomaly_score"]
        }
    except Exception:
        risk_summary = None

    return {
        "realtime_stats": realtime_stats,
        "gmv_trend": gmv_trend,
        "conversion_trend": conversion_trend,
        "province_rank": province_rank,
        "category_rank": category_rank,
        "total_gmv_today": round(total_gmv_today, 2),
        "total_orders_today": total_orders_today,
        "avg_conversion_rate": round(avg_conversion_rate, 2),
        "risk_summary": risk_summary
    }


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000, workers=4)
