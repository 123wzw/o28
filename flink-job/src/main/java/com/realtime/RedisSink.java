package com.realtime;

import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.sink.RichSinkFunction;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import java.time.Duration;

public class RedisSink<T> extends RichSinkFunction<T> {

    private final String redisHost;
    private final int redisPort;
    private final RedisMapper<T> mapper;
    private transient JedisPool jedisPool;

    public RedisSink(String redisHost, int redisPort, RedisMapper<T> mapper) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.mapper = mapper;
    }

    @Override
    public void open(Configuration parameters) throws Exception {
        super.open(parameters);
        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(128);
        poolConfig.setMaxIdle(32);
        poolConfig.setMinIdle(8);
        poolConfig.setMaxWait(Duration.ofMillis(3000));
        poolConfig.setTestOnBorrow(true);
        poolConfig.setTestOnReturn(true);
        poolConfig.setTestWhileIdle(true);

        jedisPool = new JedisPool(poolConfig, redisHost, redisPort, 5000);
    }

    @Override
    public void invoke(T value, Context context) throws Exception {
        if (jedisPool == null || value == null) {
            return;
        }

        try (Jedis jedis = jedisPool.getResource()) {
            RedisCommand command = mapper.getCommand(value);

            switch (command.getOperation()) {
                case SET:
                    jedis.set(command.getKey(), command.getValue());
                    if (command.getExpireSeconds() > 0) {
                        jedis.expire(command.getKey(), command.getExpireSeconds());
                    }
                    break;
                case HSET:
                    jedis.hset(command.getKey(), command.getField(), command.getValue());
                    if (command.getExpireSeconds() > 0) {
                        jedis.expire(command.getKey(), command.getExpireSeconds());
                    }
                    break;
                case LPUSH:
                    jedis.lpush(command.getKey(), command.getValue());
                    jedis.ltrim(command.getKey(), 0, 59);
                    break;
                case ZADD:
                    jedis.zadd(command.getKey(), command.getScore(), command.getValue());
                    break;
                case INCRBY:
                    jedis.incrByFloat(command.getKey(), Double.parseDouble(command.getValue()));
                    break;
                case INCRBY_H:
                    jedis.hincrByFloat(command.getKey(), command.getField(), Double.parseDouble(command.getValue()));
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported Redis operation: " + command.getOperation());
            }
        } catch (Exception e) {
            throw new RuntimeException("Error writing to Redis", e);
        }
    }

    @Override
    public void close() throws Exception {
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
            SET, HSET, LPUSH, ZADD, INCRBY, INCRBY_H
        }

        private final Operation operation;
        private final String key;
        private final String field;
        private final String value;
        private final double score;
        private final int expireSeconds;

        private RedisCommand(Operation operation, String key, String field, String value, double score, int expireSeconds) {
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
}
