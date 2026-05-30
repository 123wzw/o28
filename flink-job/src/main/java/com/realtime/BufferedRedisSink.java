package com.realtime;

import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.sink.RichSinkFunction;
import org.apache.flink.streaming.api.watermark.Watermark;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.Pipeline;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class BufferedRedisSink<T> extends RichSinkFunction<T> {

    private final String redisHost;
    private final int redisPort;
    private final int batchSize;
    private final long batchIntervalMs;
    private final RedisMapper<T> mapper;

    private transient JedisPool jedisPool;
    private transient List<T> buffer;
    private transient ScheduledExecutorService scheduler;
    private transient final Object bufferLock = new Object();
    private transient AtomicLong totalWritten;
    private transient AtomicLong totalFailed;
    private transient long lastFlushTime;

    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 100;

    public BufferedRedisSink(String redisHost, int redisPort, RedisMapper<T> mapper,
                             int batchSize, long batchIntervalMs) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.mapper = mapper;
        this.batchSize = batchSize;
        this.batchIntervalMs = batchIntervalMs;
    }

    @Override
    public void open(Configuration parameters) throws Exception {
        super.open(parameters);

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(256);
        poolConfig.setMaxIdle(64);
        poolConfig.setMinIdle(16);
        poolConfig.setMaxWait(Duration.ofMillis(5000));
        poolConfig.setTestOnBorrow(false);
        poolConfig.setTestOnReturn(false);
        poolConfig.setTestWhileIdle(true);
        poolConfig.setTimeBetweenEvictionRunsMillis(30000);
        poolConfig.setMinEvictableIdleTimeMillis(60000);
        poolConfig.setNumTestsPerEvictionRun(10);
        poolConfig.setBlockWhenExhausted(true);

        jedisPool = new JedisPool(poolConfig, redisHost, redisPort, 5000);

        buffer = new ArrayList<>(batchSize);
        totalWritten = new AtomicLong(0);
        totalFailed = new AtomicLong(0);
        lastFlushTime = System.currentTimeMillis();

        scheduler = Executors.newSingleThreadScheduledExecutor(
            r -> {
                Thread t = new Thread(r, "redis-flush-thread");
                t.setDaemon(true);
                return t;
            }
        );

        scheduler.scheduleAtFixedRate(
            this::tryFlushByInterval,
            batchIntervalMs,
            batchIntervalMs,
            TimeUnit.MILLISECONDS
        );
    }

    @Override
    public void invoke(T value, Context context) throws Exception {
        if (value == null) {
            return;
        }

        synchronized (bufferLock) {
            buffer.add(value);

            if (buffer.size() >= batchSize) {
                flush();
            }
        }
    }

    private void tryFlushByInterval() {
        try {
            synchronized (bufferLock) {
                if (!buffer.isEmpty()
                    && System.currentTimeMillis() - lastFlushTime >= batchIntervalMs) {
                    flush();
                }
            }
        } catch (Exception e) {
            totalFailed.incrementAndGet();
        }
    }

    private void flush() {
        if (buffer.isEmpty()) {
            return;
        }

        List<T> toWrite = new ArrayList<>(buffer);
        buffer.clear();
        lastFlushTime = System.currentTimeMillis();

        executeWithRetry(toWrite);
    }

    private void executeWithRetry(List<T> batch) {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                executePipeline(batch);
                totalWritten.addAndGet(batch.size());
                return;
            } catch (Exception e) {
                if (attempt == MAX_RETRIES) {
                    totalFailed.addAndGet(batch.size());
                    return;
                }
                try {
                    Thread.sleep(RETRY_DELAY_MS * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void executePipeline(List<T> batch) {
        try (Jedis jedis = jedisPool.getResource()) {
            Pipeline pipeline = jedis.pipelined();

            for (T value : batch) {
                RedisCommand command = mapper.getCommand(value);
                if (command == null) continue;

                switch (command.getOperation()) {
                    case SET:
                        pipeline.set(command.getKey(), command.getValue());
                        if (command.getExpireSeconds() > 0) {
                            pipeline.expire(command.getKey(), command.getExpireSeconds());
                        }
                        break;
                    case HSET:
                        pipeline.hset(command.getKey(), command.getField(), command.getValue());
                        if (command.getExpireSeconds() > 0) {
                            pipeline.expire(command.getKey(), command.getExpireSeconds());
                        }
                        break;
                    case HSET_SALTED:
                        pipeline.hset(command.getKey(), command.getField(), command.getValue());
                        if (command.getExpireSeconds() > 0) {
                            pipeline.expire(command.getKey(), command.getExpireSeconds());
                        }
                        break;
                    case LPUSH:
                        pipeline.lpush(command.getKey(), command.getValue());
                        pipeline.ltrim(command.getKey(), 0, 59);
                        break;
                    case ZADD:
                        pipeline.zadd(command.getKey(), command.getScore(), command.getValue());
                        break;
                    case INCRBY:
                        pipeline.incrByFloat(command.getKey(), Double.parseDouble(command.getValue()));
                        break;
                    case INCRBY_H:
                        pipeline.hincrByFloat(command.getKey(), command.getField(), Double.parseDouble(command.getValue()));
                        break;
                    default:
                        break;
                }
            }

            pipeline.sync();
        }
    }

    @Override
    public void close() throws Exception {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            scheduler.awaitTermination(5, TimeUnit.SECONDS);
        }

        synchronized (bufferLock) {
            if (!buffer.isEmpty()) {
                flush();
            }
        }

        super.close();
        if (jedisPool != null && !jedisPool.isClosed()) {
            jedisPool.close();
        }
    }

    public interface RedisMapper<T> {
        RedisCommand getCommand(T value);
    }

    public static class RedisCommand {
        public enum Operation {
            SET, HSET, HSET_SALTED, LPUSH, ZADD, INCRBY, INCRBY_H
        }

        private final Operation operation;
        private final String key;
        private final String field;
        private final String value;
        private final double score;
        private final int expireSeconds;

        private RedisCommand(Operation operation, String key, String field, String value,
                             double score, int expireSeconds) {
            this.operation = operation;
            this.key = key;
            this.field = field;
            this.value = value;
            this.score = score;
            this.expireSeconds = expireSeconds;
        }

        public static RedisCommand set(String key, String value, int expireSeconds) {
            return new RedisCommand(Operation.SET, key, null, value, 0, expireSeconds);
        }

        public static RedisCommand hset(String key, String field, String value, int expireSeconds) {
            return new RedisCommand(Operation.HSET, key, field, value, 0, expireSeconds);
        }

        public static RedisCommand hsetSalted(String key, String field, String value, int expireSeconds) {
            return new RedisCommand(Operation.HSET_SALTED, key, field, value, 0, expireSeconds);
        }

        public static RedisCommand lpush(String key, String value) {
            return new RedisCommand(Operation.LPUSH, key, null, value, 0, 0);
        }

        public static RedisCommand zadd(String key, String value, double score) {
            return new RedisCommand(Operation.ZADD, key, null, value, score, 0);
        }

        public static RedisCommand incrBy(String key, double value) {
            return new RedisCommand(Operation.INCRBY, key, null, String.valueOf(value), 0, 0);
        }

        public static RedisCommand hincrBy(String key, String field, double value, int expireSeconds) {
            return new RedisCommand(Operation.INCRBY_H, key, field, String.valueOf(value), 0, expireSeconds);
        }

        public Operation getOperation() { return operation; }
        public String getKey() { return key; }
        public String getField() { return field; }
        public String getValue() { return value; }
        public double getScore() { return score; }
        public int getExpireSeconds() { return expireSeconds; }
    }

    public static class KeySalting {
        public static final int DEFAULT_SALT_BUCKETS = 8;

        public static String saltKey(String baseKey, String saltValue) {
            int bucket = Math.abs(saltValue.hashCode()) % DEFAULT_SALT_BUCKETS;
            return baseKey + ":s" + bucket;
        }

        public static String[] getAllSaltedKeys(String baseKey) {
            String[] keys = new String[DEFAULT_SALT_BUCKETS];
            for (int i = 0; i < DEFAULT_SALT_BUCKETS; i++) {
                keys[i] = baseKey + ":s" + i;
            }
            return keys;
        }
    }
}
