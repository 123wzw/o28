package com.realtime;

import org.apache.flink.types.Row;
import com.alibaba.fastjson.JSONObject;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class RedisMappers {

    private static final DateTimeFormatter KEY_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");

    private static String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        java.time.LocalDateTime dt = (java.time.LocalDateTime) timestamp;
        return dt.format(KEY_FORMATTER);
    }

    private static JSONObject rowToJson(Row row, String... keys) {
        JSONObject json = new JSONObject();
        for (int i = 0; i < keys.length && i < row.getArity(); i++) {
            Object value = row.getField(i);
            json.put(keys[i], value != null ? value.toString() : "");
        }
        return json;
    }
}

class RedisGmvMapper implements RedisSink.RedisMapper<Row> {
    @Override
    public RedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object gmv = row.getField(2);
        Object orderCount = row.getField(3);
        Object productCount = row.getField(4);

        String minuteKey = formatTimestamp(windowStart);

        JSONObject json = new JSONObject();
        json.put("minute", minuteKey);
        json.put("gmv", gmv != null ? gmv.toString() : "0");
        json.put("order_count", orderCount != null ? orderCount.toString() : "0");
        json.put("product_count", productCount != null ? productCount.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return RedisSink.RedisCommand.hset(
            "gmv:minute",
            minuteKey,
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

class RedisConversionMapper implements RedisSink.RedisMapper<Row> {
    @Override
    public RedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object paidOrders = row.getField(2);
        Object totalOrders = row.getField(3);
        Object conversionRate = row.getField(4);

        String minuteKey = formatTimestamp(windowStart);

        JSONObject json = new JSONObject();
        json.put("minute", minuteKey);
        json.put("paid_orders", paidOrders != null ? paidOrders.toString() : "0");
        json.put("total_orders", totalOrders != null ? totalOrders.toString() : "0");
        json.put("conversion_rate", conversionRate != null ? conversionRate.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return RedisSink.RedisCommand.hset(
            "conversion:minute",
            minuteKey,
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

class RedisProvinceMapper implements RedisSink.RedisMapper<Row> {
    @Override
    public RedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object province = row.getField(1);
        Object salesAmount = row.getField(2);
        Object orderCount = row.getField(3);

        String minuteKey = formatTimestamp(windowStart);
        String provinceName = province != null ? province.toString() : "unknown";

        JSONObject json = new JSONObject();
        json.put("province", provinceName);
        json.put("sales_amount", salesAmount != null ? salesAmount.toString() : "0");
        json.put("order_count", orderCount != null ? orderCount.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return RedisSink.RedisCommand.hset(
            "province:minute:" + minuteKey,
            provinceName,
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

class RedisCategoryMapper implements RedisSink.RedisMapper<Row> {
    @Override
    public RedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object category = row.getField(1);
        Object salesAmount = row.getField(2);
        Object orderCount = row.getField(3);

        String minuteKey = formatTimestamp(windowStart);
        String categoryName = category != null ? category.toString() : "unknown";

        JSONObject json = new JSONObject();
        json.put("category", categoryName);
        json.put("sales_amount", salesAmount != null ? salesAmount.toString() : "0");
        json.put("order_count", orderCount != null ? orderCount.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return RedisSink.RedisCommand.hset(
            "category:minute:" + minuteKey,
            categoryName,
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

class RedisRealtimeMapper implements RedisSink.RedisMapper<Row> {
    @Override
    public RedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object last5sGmv = row.getField(1);
        Object last5sOrders = row.getField(2);

        JSONObject json = new JSONObject();
        json.put("last_5s_gmv", last5sGmv != null ? last5sGmv.toString() : "0");
        json.put("last_5s_orders", last5sOrders != null ? last5sOrders.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return RedisSink.RedisCommand.set(
            "realtime:stats",
            json.toJSONString(),
            3600
        );
    }
}
