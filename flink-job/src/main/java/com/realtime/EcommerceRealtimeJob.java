package com.realtime;

import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.serialization.SimpleStringSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.datastream.SingleOutputStreamOperator;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.environment.CheckpointConfig;
import org.apache.flink.streaming.connectors.kafka.FlinkKafkaConsumer;
import org.apache.flink.table.api.EnvironmentSettings;
import org.apache.flink.table.api.Table;
import org.apache.flink.table.api.bridge.java.StreamTableEnvironment;
import org.apache.flink.types.Row;
import com.realtime.risk.*;
import com.alibaba.fastjson.JSONObject;

import java.time.Duration;
import java.util.Properties;

public class EcommerceRealtimeJob {

    private static final String KAFKA_BOOTSTRAP_SERVERS = "kafka:9092";
    private static final String KAFKA_TOPIC = "ecommerce_orders";
    private static final String REDIS_HOST = "redis";
    private static final int REDIS_PORT = 6379;

    private static final int SOURCE_PARALLELISM = 16;
    private static final int AGG_PARALLELISM = 16;
    private static final int SINK_PARALLELISM = 8;

    private static final int BATCH_SIZE = 500;
    private static final long BATCH_INTERVAL_MS = 2000;

    public static void main(String[] args) throws Exception {
        Configuration conf = new Configuration();
        conf.setString("state.backend", "rocksdb");
        conf.setString("state.checkpoints.dir", "file:///flink-checkpoints");
        conf.setString("state.backend.rocksdb.timer.service.factory", "ROCKSDB");
        conf.setString("state.backend.incremental", "true");
        conf.setString("execution.checkpointing.interval", "30000");
        conf.setString("execution.checkpointing.mode", "EXACTLY_ONCE");
        conf.setString("execution.checkpointing.timeout", "120000");
        conf.setString("execution.checkpointing.min-pause", "5000");
        conf.setString("execution.checkpointing.max-concurrent-checkpoints", "1");
        conf.setString("pipeline.auto-watermark-interval", "500");
        conf.setString("pipeline.object-reuse", "true");
        conf.setString("taskmanager.network.request-backoff.max", "60000");
        conf.setString("taskmanager.network.request-backoff.min", "100");
        conf.setString("table.exec.mini-batch.enabled", "true");
        conf.setString("table.exec.mini-batch.allow-latency", "5s");
        conf.setString("table.exec.mini-batch.size", "5000");
        conf.setString("table.exec.deduplicate.mini-batch.enabled", "true");
        conf.setString("table.exec.source.idle-timeout", "30s");
        conf.setString("pipeline.operator-chaining", "true");

        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment(conf);
        env.enableCheckpointing(30000, CheckpointConfig.ExternalizedCheckpointCleanup.RETAIN_ON_CANCELLATION);
        env.getCheckpointConfig().setTolerableCheckpointFailureNumber(3);
        env.getConfig().setAutoWatermarkInterval(500L);

        EnvironmentSettings settings = EnvironmentSettings
                .newInstance()
                .inStreamingMode()
                .build();

        StreamTableEnvironment tableEnv = StreamTableEnvironment.create(env, settings);

        createKafkaSourceTable(tableEnv);
        createCleanedOrdersView(tableEnv);
        executeGmvCalculation(tableEnv);
        executeConversionRateCalculation(tableEnv);
        executeProvinceSalesCalculation(tableEnv);
        executeCategorySalesCalculation(tableEnv);
        executeRealTimeStatsCalculation(tableEnv);

        executeRiskDetection(env);
        executeRiskClusterDetection(tableEnv);

        env.execute("Ecommerce Realtime Processing Job - Optimized for 50K QPS with Risk Control");
    }

    private static void createKafkaSourceTable(StreamTableEnvironment tableEnv) {
        String sourceDDL = "CREATE TABLE kafka_orders (\n" +
                "    order_id STRING,\n" +
                "    user_id BIGINT,\n" +
                "    product_id BIGINT,\n" +
                "    category STRING,\n" +
                "    product_name STRING,\n" +
                "    price DECIMAL(10, 2),\n" +
                "    quantity INT,\n" +
                "    amount DECIMAL(12, 2),\n" +
                "    province STRING,\n" +
                "    city STRING,\n" +
                "    status STRING,\n" +
                "    pay_method STRING,\n" +
                "    create_time BIGINT,\n" +
                "    pay_time BIGINT,\n" +
                "    is_valid BOOLEAN,\n" +
                "    ip STRING,\n" +
                "    device_fingerprint STRING,\n" +
                "    register_days INT,\n" +
                "    history_order_count INT,\n" +
                "    pay_interval_ms INT,\n" +
                "    user_level INT,\n" +
                "    ts AS TO_TIMESTAMP_LTZ(create_time, 3),\n" +
                "    WATERMARK FOR ts AS ts - INTERVAL '5' SECOND\n" +
                ") WITH (\n" +
                "    'connector' = 'kafka',\n" +
                "    'topic' = '" + KAFKA_TOPIC + "',\n" +
                "    'properties.bootstrap.servers' = '" + KAFKA_BOOTSTRAP_SERVERS + "',\n" +
                "    'properties.group.id' = 'flink-ecommerce-group-v3',\n" +
                "    'scan.startup.mode' = 'latest-offset',\n" +
                "    'format' = 'json',\n" +
                "    'json.fail-on-missing-field' = 'false',\n" +
                "    'json.ignore-parse-errors' = 'true',\n" +
                "    'properties.fetch.max.bytes' = '10485760',\n" +
                "    'properties.fetch.max.wait.ms' = '100',\n" +
                "    'properties.max.partition.fetch.bytes' = '1048576',\n" +
                "    'properties.fetch.min.bytes' = '1048576',\n" +
                "    'scan.topic-partition-discovery.interval' = '300000',\n" +
                "    'source.parallelism' = '" + SOURCE_PARALLELISM + "'\n" +
                ")";

        tableEnv.executeSql(sourceDDL);
    }

    private static void createCleanedOrdersView(StreamTableEnvironment tableEnv) {
        String cleanDDL = "CREATE TEMPORARY VIEW cleaned_orders AS\n" +
                "SELECT\n" +
                "    order_id,\n" +
                "    user_id,\n" +
                "    product_id,\n" +
                "    category,\n" +
                "    product_name,\n" +
                "    price,\n" +
                "    quantity,\n" +
                "    amount,\n" +
                "    province,\n" +
                "    city,\n" +
                "    status,\n" +
                "    pay_method,\n" +
                "    create_time,\n" +
                "    pay_time,\n" +
                "    ts\n" +
                "FROM kafka_orders\n" +
                "WHERE is_valid = true\n" +
                "  AND amount > 0\n" +
                "  AND price > 0\n" +
                "  AND province IS NOT NULL\n" +
                "  AND province <> ''\n" +
                "  AND create_time > 0";

        tableEnv.executeSql(cleanDDL);
    }

    private static void executeGmvCalculation(StreamTableEnvironment tableEnv) {
        String gmvSQL = "SELECT\n" +
                "    window_start AS minute_start,\n" +
                "    window_end AS minute_end,\n" +
                "    SUM(amount) AS gmv,\n" +
                "    COUNT(DISTINCT order_id) AS order_count,\n" +
                "    SUM(quantity) AS product_count\n" +
                "FROM TABLE(\n" +
                "    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)\n" +
                ")\n" +
                "WHERE status = 'paid'\n" +
                "GROUP BY window_start, window_end";

        Table gmvTable = tableEnv.sqlQuery(gmvSQL);
        DataStream<Row> gmvStream = tableEnv.toDataStream(gmvTable);

        gmvStream
            .setParallelism(AGG_PARALLELISM)
            .rebalance()
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new OptimizedGmvMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("BufferedRedisSink-GMV")
            .uid("sink-gmv-buffered");
    }

    private static void executeConversionRateCalculation(StreamTableEnvironment tableEnv) {
        String conversionSQL = "SELECT\n" +
                "    window_start AS minute_start,\n" +
                "    window_end AS minute_end,\n" +
                "    COUNT(DISTINCT CASE WHEN status = 'paid' THEN order_id END) AS paid_orders,\n" +
                "    COUNT(DISTINCT order_id) AS total_orders,\n" +
                "    CASE\n" +
                "        WHEN COUNT(DISTINCT order_id) > 0\n" +
                "        THEN ROUND(COUNT(DISTINCT CASE WHEN status = 'paid' THEN order_id END) * 100.0 / COUNT(DISTINCT order_id), 2)\n" +
                "        ELSE 0\n" +
                "    END AS conversion_rate\n" +
                "FROM TABLE(\n" +
                "    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)\n" +
                ")\n" +
                "GROUP BY window_start, window_end";

        Table conversionTable = tableEnv.sqlQuery(conversionSQL);
        DataStream<Row> conversionStream = tableEnv.toDataStream(conversionTable);

        conversionStream
            .setParallelism(AGG_PARALLELISM)
            .rebalance()
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new OptimizedConversionMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("BufferedRedisSink-Conversion")
            .uid("sink-conversion-buffered");
    }

    private static void executeProvinceSalesCalculation(StreamTableEnvironment tableEnv) {
        String provinceSQL = "SELECT\n" +
                "    window_start AS minute_start,\n" +
                "    province,\n" +
                "    SUM(amount) AS sales_amount,\n" +
                "    COUNT(DISTINCT order_id) AS order_count\n" +
                "FROM TABLE(\n" +
                "    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)\n" +
                ")\n" +
                "WHERE status = 'paid'\n" +
                "GROUP BY window_start, province";

        Table provinceTable = tableEnv.sqlQuery(provinceSQL);
        DataStream<Row> provinceStream = tableEnv.toDataStream(provinceTable);

        provinceStream
            .setParallelism(AGG_PARALLELISM)
            .keyBy(row -> row.getField(1) != null ? row.getField(1).toString() : "unknown")
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new OptimizedProvinceMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("BufferedRedisSink-Province-Salted")
            .uid("sink-province-buffered-salted");
    }

    private static void executeCategorySalesCalculation(StreamTableEnvironment tableEnv) {
        String categorySQL = "SELECT\n" +
                "    window_start AS minute_start,\n" +
                "    category,\n" +
                "    SUM(amount) AS sales_amount,\n" +
                "    COUNT(DISTINCT order_id) AS order_count\n" +
                "FROM TABLE(\n" +
                "    TUMBLE(TABLE cleaned_orders, DESCRIPTOR(ts), INTERVAL '1' MINUTE)\n" +
                ")\n" +
                "WHERE status = 'paid'\n" +
                "GROUP BY window_start, category";

        Table categoryTable = tableEnv.sqlQuery(categorySQL);
        DataStream<Row> categoryStream = tableEnv.toDataStream(categoryTable);

        categoryStream
            .setParallelism(AGG_PARALLELISM)
            .keyBy(row -> row.getField(1) != null ? row.getField(1).toString() : "unknown")
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new OptimizedCategoryMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("BufferedRedisSink-Category-Salted")
            .uid("sink-category-buffered-salted");
    }

    private static void executeRealTimeStatsCalculation(StreamTableEnvironment tableEnv) {
        String realtimeSQL = "SELECT\n" +
                "    TUMBLE_START(ts, INTERVAL '5' SECOND) AS window_start,\n" +
                "    SUM(CASE WHEN status = 'paid' THEN amount ELSE 0 END) AS last_5s_gmv,\n" +
                "    COUNT(DISTINCT order_id) AS last_5s_orders\n" +
                "FROM cleaned_orders\n" +
                "GROUP BY TUMBLE(ts, INTERVAL '5' SECOND)";

        Table realtimeTable = tableEnv.sqlQuery(realtimeSQL);
        DataStream<Row> realtimeStream = tableEnv.toDataStream(realtimeTable);

        realtimeStream
            .setParallelism(AGG_PARALLELISM)
            .rebalance()
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new OptimizedRealtimeMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(4)
            .name("BufferedRedisSink-Realtime")
            .uid("sink-realtime-buffered");
    }

    private static void executeRiskDetection(StreamExecutionEnvironment env) {
        Properties props = new Properties();
        props.setProperty("bootstrap.servers", KAFKA_BOOTSTRAP_SERVERS);
        props.setProperty("group.id", "flink-risk-detection-v1");
        props.setProperty("auto.offset.reset", "latest");

        FlinkKafkaConsumer<String> consumer = new FlinkKafkaConsumer<>(
            KAFKA_TOPIC,
            new SimpleStringSchema(),
            props
        );

        DataStream<String> rawStream = env
            .addSource(consumer)
            .setParallelism(SOURCE_PARALLELISM)
            .name("Kafka-Risk-Source")
            .uid("kafka-risk-source");

        DataStream<RiskFeatureExtractor.RiskOrderData> orderStream = rawStream
            .map(json -> {
                RiskFeatureExtractor.RiskOrderData order = new RiskFeatureExtractor.RiskOrderData();
                try {
                    JSONObject obj = JSONObject.parseObject(json);
                    order.orderId = obj.getString("order_id");
                    order.userId = obj.getLongValue("user_id");
                    order.category = obj.getString("category");
                    order.price = obj.getDoubleValue("price");
                    order.quantity = obj.getIntValue("quantity");
                    order.amount = obj.getDoubleValue("amount");
                    order.province = obj.getString("province");
                    order.status = obj.getString("status");
                    order.payMethod = obj.getString("pay_method");
                    order.createTime = obj.getLongValue("create_time");
                    order.ip = obj.getString("ip");

                    JSONObject deviceObj = obj.getJSONObject("device_fingerprint");
                    if (deviceObj != null) {
                        order.deviceId = deviceObj.getString("device_id");
                        order.deviceType = deviceObj.getString("device_type");
                        order.browser = deviceObj.getString("browser");
                    }

                    order.registerDays = obj.getIntValue("register_days");
                    order.historyOrderCount = obj.getIntValue("history_order_count");
                    order.payIntervalMs = obj.getIntValue("pay_interval_ms");
                    order.userLevel = obj.getIntValue("user_level");
                } catch (Exception ignored) {}
                return order;
            })
            .setParallelism(SOURCE_PARALLELISM)
            .name("Parse-Risk-Data")
            .uid("parse-risk-data");

        DataStream<RiskResult> riskResultStream = orderStream
            .keyBy(order -> order.ip != null ? order.ip : "unknown")
            .process(new RiskAnomalyDetector())
            .setParallelism(AGG_PARALLELISM)
            .name("Risk-Anomaly-Detector")
            .uid("risk-anomaly-detector");

        DataStream<RiskResult> highRiskStream = riskResultStream
            .filter(RiskResult::isAnomaly)
            .setParallelism(AGG_PARALLELISM)
            .name("Filter-High-Risk")
            .uid("filter-high-risk");

        highRiskStream
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new RiskRedisMappers.RiskAnomalyMapper(),
                100, 500
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("RedisSink-Risk-Anomaly")
            .uid("sink-risk-anomaly");

        highRiskStream
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new BufferedRedisSink.RedisMapper<RiskResult>() {
                    @Override
                    public BufferedRedisSink.RedisCommand getCommand(RiskResult result) {
                        String minuteKey = new java.text.SimpleDateFormat("yyyyMMddHHmm")
                            .format(new java.util.Date(result.detectTime));
                        return BufferedRedisSink.RedisCommand.lpush(
                            "risk:recent:" + minuteKey,
                            result.toJson()
                        );
                    }
                },
                100, 500
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("RedisSink-Risk-Recent")
            .uid("sink-risk-recent");
    }

    private static void executeRiskClusterDetection(StreamTableEnvironment tableEnv) {
        String ipClusterSQL = "SELECT\n" +
                "    TUMBLE_START(ts, INTERVAL '1' MINUTE) AS window_start,\n" +
                "    'ip' AS cluster_type,\n" +
                "    ip AS cluster_key,\n" +
                "    COUNT(DISTINCT order_id) AS order_count,\n" +
                "    COUNT(DISTINCT user_id) AS user_count\n" +
                "FROM kafka_orders\n" +
                "WHERE ip IS NOT NULL AND ip <> ''\n" +
                "GROUP BY TUMBLE(ts, INTERVAL '1' MINUTE), ip\n" +
                "HAVING COUNT(DISTINCT order_id) >= 3";

        Table ipClusterTable = tableEnv.sqlQuery(ipClusterSQL);
        DataStream<Row> ipClusterStream = tableEnv.toDataStream(ipClusterTable);

        ipClusterStream
            .setParallelism(AGG_PARALLELISM)
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new RiskRedisMappers.RiskClusterMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("RedisSink-Risk-IP-Cluster")
            .uid("sink-risk-ip-cluster");

        String deviceClusterSQL = "SELECT\n" +
                "    TUMBLE_START(ts, INTERVAL '1' MINUTE) AS window_start,\n" +
                "    'device' AS cluster_type,\n" +
                "    JSON_VALUE(device_fingerprint, '$.device_id') AS cluster_key,\n" +
                "    COUNT(DISTINCT order_id) AS order_count,\n" +
                "    COUNT(DISTINCT user_id) AS user_count\n" +
                "FROM kafka_orders\n" +
                "WHERE device_fingerprint IS NOT NULL\n" +
                "GROUP BY TUMBLE(ts, INTERVAL '1' MINUTE), JSON_VALUE(device_fingerprint, '$.device_id')\n" +
                "HAVING COUNT(DISTINCT order_id) >= 3";

        Table deviceClusterTable = tableEnv.sqlQuery(deviceClusterSQL);
        DataStream<Row> deviceClusterStream = tableEnv.toDataStream(deviceClusterTable);

        deviceClusterStream
            .setParallelism(AGG_PARALLELISM)
            .addSink(new BufferedRedisSink<>(
                REDIS_HOST, REDIS_PORT,
                new RiskRedisMappers.RiskClusterMapper(),
                BATCH_SIZE, BATCH_INTERVAL_MS
            ))
            .setParallelism(SINK_PARALLELISM)
            .name("RedisSink-Risk-Device-Cluster")
            .uid("sink-risk-device-cluster");
    }
}
