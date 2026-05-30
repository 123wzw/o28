package com.realtime;

import org.apache.flink.types.Row;
import com.alibaba.fastjson.JSONObject;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class OptimizedRedisMappers {

    private static final DateTimeFormatter KEY_FORMATTER =
        DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private static String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        LocalDateTime dt = (LocalDateTime) timestamp;
        return dt.format(KEY_FORMATTER);
    }
}

class OptimizedGmvMapper implements BufferedRedisSink.RedisMapper<Row> {
    @Override
    public BufferedRedisSink.RedisCommand getCommand(Row row) {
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

        return BufferedRedisSink.RedisCommand.hset(
            "gmv:minute",
            minuteKey,
            json.toJSONString(),
            86400
        );
    }

    private String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        LocalDateTime dt = (LocalDateTime) timestamp;
        return dt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
    }
}

class OptimizedConversionMapper implements BufferedRedisSink.RedisMapper<Row> {
    @Override
    public BufferedRedisSink.RedisCommand getCommand(Row row) {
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

        return BufferedRedisSink.RedisCommand.hset(
            "conversion:minute",
            minuteKey,
            json.toJSONString(),
            86400
        );
    }

    private String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        LocalDateTime dt = (LocalDateTime) timestamp;
        return dt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
    }
}

class OptimizedProvinceMapper implements BufferedRedisSink.RedisMapper<Row> {
    private static final int SALT_BUCKETS = BufferedRedisSink.KeySalting.DEFAULT_SALT_BUCKETS;

    @Override
    public BufferedRedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object province = row.getField(1);
        Object salesAmount = row.getField(2);
        Object orderCount = row.getField(3);

        String minuteKey = formatTimestamp(windowStart);
        String provinceName = province != null ? province.toString() : "unknown";

        String baseKey = "province:minute:" + minuteKey;
        String saltedKey = BufferedRedisSink.KeySalting.saltKey(baseKey, provinceName);

        JSONObject json = new JSONObject();
        json.put("province", provinceName);
        json.put("sales_amount", salesAmount != null ? salesAmount.toString() : "0");
        json.put("order_count", orderCount != null ? orderCount.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return BufferedRedisSink.RedisCommand.hsetSalted(
            saltedKey,
            provinceName,
            json.toJSONString(),
            7200
        );
    }

    private String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        LocalDateTime dt = (LocalDateTime) timestamp;
        return dt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
    }
}

class OptimizedCategoryMapper implements BufferedRedisSink.RedisMapper<Row> {
    @Override
    public BufferedRedisSink.RedisCommand getCommand(Row row) {
        Object windowStart = row.getField(0);
        Object category = row.getField(1);
        Object salesAmount = row.getField(2);
        Object orderCount = row.getField(3);

        String minuteKey = formatTimestamp(windowStart);
        String categoryName = category != null ? category.toString() : "unknown";

        String baseKey = "category:minute:" + minuteKey;
        String saltedKey = BufferedRedisSink.KeySalting.saltKey(baseKey, categoryName);

        JSONObject json = new JSONObject();
        json.put("category", categoryName);
        json.put("sales_amount", salesAmount != null ? salesAmount.toString() : "0");
        json.put("order_count", orderCount != null ? orderCount.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return BufferedRedisSink.RedisCommand.hsetSalted(
            saltedKey,
            categoryName,
            json.toJSONString(),
            7200
        );
    }

    private String formatTimestamp(Object timestamp) {
        if (timestamp == null) return "";
        LocalDateTime dt = (LocalDateTime) timestamp;
        return dt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
    }
}

class OptimizedRealtimeMapper implements BufferedRedisSink.RedisMapper<Row> {
    @Override
    public BufferedRedisSink.RedisCommand getCommand(Row row) {
        Object last5sGmv = row.getField(1);
        Object last5sOrders = row.getField(2);

        JSONObject json = new JSONObject();
        json.put("last_5s_gmv", last5sGmv != null ? last5sGmv.toString() : "0");
        json.put("last_5s_orders", last5sOrders != null ? last5sOrders.toString() : "0");
        json.put("timestamp", System.currentTimeMillis());

        return BufferedRedisSink.RedisCommand.set(
            "realtime:stats",
            json.toJSONString(),
            3600
        );
    }
}
