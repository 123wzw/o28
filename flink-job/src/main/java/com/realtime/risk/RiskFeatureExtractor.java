package com.realtime.risk;

import java.io.Serializable;
import java.util.*;

public class RiskFeatureExtractor implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final double AMOUNT_THRESHOLD = 5000.0;
    private static final int QUANTITY_THRESHOLD = 10;
    private static final int PAY_INTERVAL_THRESHOLD = 1000;
    private static final int REGISTER_DAYS_THRESHOLD = 7;
    private static final int HISTORY_ORDER_THRESHOLD = 3;

    public static final String[] FEATURE_NAMES = {
        "amount_zscore",
        "quantity_zscore",
        "pay_interval_zscore",
        "register_days_score",
        "history_order_score",
        "user_level_score",
        "price_deviation_score"
    };

    private final Map<String, Double> featureMeans;
    private final Map<String, Double> featureStds;

    public RiskFeatureExtractor() {
        featureMeans = new HashMap<>();
        featureStds = new HashMap<>();

        featureMeans.put("amount", 1500.0);
        featureMeans.put("quantity", 2.0);
        featureMeans.put("pay_interval", 8000.0);
        featureMeans.put("register_days", 180.0);
        featureMeans.put("history_order", 30.0);
        featureMeans.put("user_level", 3.0);
        featureMeans.put("price_deviation", 0.0);

        featureStds.put("amount", 2000.0);
        featureStds.put("quantity", 3.0);
        featureStds.put("pay_interval", 10000.0);
        featureStds.put("register_days", 200.0);
        featureStds.put("history_order", 50.0);
        featureStds.put("user_level", 1.5);
        featureStds.put("price_deviation", 1.0);
    }

    public double[] extractFeatures(RiskOrderData order) {
        double[] features = new double[7];

        features[0] = zScore(order.amount, "amount");
        features[1] = zScore(order.quantity, "quantity");
        features[2] = zScore(order.payIntervalMs, "pay_interval");
        features[3] = normalizeRegisterDays(order.registerDays);
        features[4] = normalizeHistoryOrder(order.historyOrderCount);
        features[5] = normalizeUserLevel(order.userLevel);
        features[6] = calculatePriceDeviation(order);

        return features;
    }

    private double zScore(double value, String feature) {
        double mean = featureMeans.getOrDefault(feature, 0.0);
        double std = featureStds.getOrDefault(feature, 1.0);
        return (value - mean) / std;
    }

    private double normalizeRegisterDays(int days) {
        return Math.min(days / 30.0, 10.0);
    }

    private double normalizeHistoryOrder(int count) {
        return Math.min(count / 10.0, 10.0);
    }

    private double normalizeUserLevel(int level) {
        return level;
    }

    private double calculatePriceDeviation(RiskOrderData order) {
        if (order.quantity == 0) return 0;
        double avgItemPrice = order.amount / order.quantity;
        double unitPrice = order.price;
        return Math.abs(avgItemPrice - unitPrice) / (unitPrice + 1);
    }

    public Map<String, Double> getFeatureScores(double[] features) {
        Map<String, Double> scores = new HashMap<>();
        for (int i = 0; i < FEATURE_NAMES.length && i < features.length; i++) {
            scores.put(FEATURE_NAMES[i], features[i]);
        }
        return scores;
    }

    public List<String> getRiskReasons(double[] features, double threshold) {
        List<String> reasons = new ArrayList<>();

        if (Math.abs(features[0]) > threshold) {
            reasons.add("订单金额异常");
        }
        if (features[1] > threshold) {
            reasons.add("购买数量异常");
        }
        if (features[2] < -threshold) {
            reasons.add("支付间隔过短");
        }
        if (features[3] < -threshold * 2) {
            reasons.add("新账号风险");
        }
        if (features[4] < -threshold) {
            reasons.add("历史订单过少");
        }
        if (features[5] < -threshold) {
            reasons.add("用户等级过低");
        }
        if (Math.abs(features[6]) > threshold) {
            reasons.add("单价异常");
        }

        return reasons;
    }

    public static class RiskOrderData implements Serializable {
        private static final long serialVersionUID = 1L;

        public String orderId;
        public long userId;
        public String category;
        public double price;
        public int quantity;
        public double amount;
        public String province;
        public String status;
        public String payMethod;
        public long createTime;
        public String ip;
        public String deviceId;
        public int registerDays;
        public int historyOrderCount;
        public int payIntervalMs;
        public int userLevel;
        public String deviceType;
        public String browser;

        public RiskOrderData() {}

        public static RiskOrderData fromJson(String json) {
            return com.alibaba.fastjson.JSON.parseObject(json, RiskOrderData.class);
        }
    }
}
