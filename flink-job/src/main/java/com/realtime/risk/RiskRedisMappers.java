package com.realtime.risk;

import com.realtime.BufferedRedisSink;
import org.apache.flink.types.Row;
import com.alibaba.fastjson.JSONObject;

public class RiskRedisMappers {

    public static class RiskAnomalyMapper implements BufferedRedisSink.RedisMapper<RiskResult> {
        @Override
        public BufferedRedisSink.RedisCommand getCommand(RiskResult result) {
            if (result == null) return null;

            String saltedKey = BufferedRedisSink.KeySalting.saltKey(
                "risk:anomaly",
                result.orderId
            );

            return BufferedRedisSink.RedisCommand.set(
                saltedKey,
                result.toJson(),
                7200
            );
        }
    }

    public static class RiskStatsMapper implements BufferedRedisSink.RedisMapper<Row> {
        @Override
        public BufferedRedisSink.RedisCommand getCommand(Row row) {
            if (row == null || row.getArity() < 5) return null;

            String windowStart = formatTimestamp(row.getField(0));
            String riskLevel = row.getField(1) != null ? row.getField(1).toString() : "未知";
            long orderCount = row.getField(2) != null ? ((Number) row.getField(2)).longValue() : 0;
            double avgScore = row.getField(3) != null ? ((Number) row.getField(3)).doubleValue() : 0.0;
            long highRiskCount = row.getField(4) != null ? ((Number) row.getField(4)).longValue() : 0;

            JSONObject json = new JSONObject();
            json.put("window", windowStart);
            json.put("risk_level", riskLevel);
            json.put("order_count", orderCount);
            json.put("avg_score", avgScore);
            json.put("high_risk_count", highRiskCount);
            json.put("timestamp", System.currentTimeMillis());

            return BufferedRedisSink.RedisCommand.hset(
                "risk:stats",
                windowStart + ":" + riskLevel,
                json.toJSONString(),
                86400
            );
        }

        private String formatTimestamp(Object timestamp) {
            if (timestamp == null) return "";
            java.time.LocalDateTime dt = (java.time.LocalDateTime) timestamp;
            return dt.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        }
    }

    public static class RiskClusterMapper implements BufferedRedisSink.RedisMapper<Row> {
        @Override
        public BufferedRedisSink.RedisCommand getCommand(Row row) {
            if (row == null || row.getArity() < 4) return null;

            String windowStart = formatTimestamp(row.getField(0));
            String clusterType = row.getField(1) != null ? row.getField(1).toString() : "unknown";
            String clusterKey = row.getField(2) != null ? row.getField(2).toString() : "unknown";
            long count = row.getField(3) != null ? ((Number) row.getField(3)).longValue() : 0;

            if (count < 3) return null;

            JSONObject json = new JSONObject();
            json.put("cluster_type", clusterType);
            json.put("cluster_key", clusterKey);
            json.put("count", count);
            json.put("window", windowStart);
            json.put("timestamp", System.currentTimeMillis());

            String saltedHashKey = "risk:cluster:" + windowStart;
            String saltedKey = BufferedRedisSink.KeySalting.saltKey(saltedHashKey, clusterKey);

            return BufferedRedisSink.RedisCommand.hset(
                saltedKey,
                clusterType + ":" + clusterKey,
                json.toJSONString(),
                7200
            );
        }

        private String formatTimestamp(Object timestamp) {
            if (timestamp == null) return "";
            java.time.LocalDateTime dt = (java.time.LocalDateTime) timestamp;
            return dt.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        }
    }
}
