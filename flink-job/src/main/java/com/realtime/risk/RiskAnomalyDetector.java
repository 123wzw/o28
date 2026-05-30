package com.realtime.risk;

import org.apache.flink.api.common.state.*;
import org.apache.flink.api.common.time.Time;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.KeyedProcessFunction;
import org.apache.flink.util.Collector;
import org.apache.flink.api.java.tuple.Tuple2;

import java.util.*;

public class RiskAnomalyDetector extends KeyedProcessFunction<String, RiskFeatureExtractor.RiskOrderData, RiskResult> {

    private transient ValueState<SimplifiedIsolationForest> forestState;
    private transient ValueState<List<double[]>> trainingSamplesState;
    private transient MapState<String, Long> ipCountState;
    private transient MapState<String, Long> deviceCountState;
    private transient ValueState<Long> lastRetrainTime;

    private static final int TRAINING_SAMPLE_SIZE = 1000;
    private static final int NUM_TREES = 30;
    private static final int MAX_DEPTH = 10;
    private static final long RETRAIN_INTERVAL = 3600000;
    private static final double ANOMALY_THRESHOLD = 0.7;

    private transient RiskFeatureExtractor featureExtractor;

    @Override
    public void open(Configuration parameters) {
        featureExtractor = new RiskFeatureExtractor();

        ValueStateDescriptor<SimplifiedIsolationForest> forestDesc =
            new ValueStateDescriptor<>("isolationForest", SimplifiedIsolationForest.class);
        forestState = getRuntimeContext().getState(forestDesc);

        ValueStateDescriptor<List<double[]>> samplesDesc =
            new ValueStateDescriptor<>("trainingSamples",
                org.apache.flink.api.common.typeinfo.TypeInformation.of(
                    new org.apache.flink.api.common.typeutils.TypeHint<List<double[]>>() {}));
        trainingSamplesState = getRuntimeContext().getState(samplesDesc);

        MapStateDescriptor<String, Long> ipCountDesc =
            new MapStateDescriptor<>("ipCount", String.class, Long.class);
        ipCountState = getRuntimeContext().getMapState(ipCountDesc);

        MapStateDescriptor<String, Long> deviceCountDesc =
            new MapStateDescriptor<>("deviceCount", String.class, Long.class);
        deviceCountState = getRuntimeContext().getMapState(deviceCountDesc);

        ValueStateDescriptor<Long> retrainTimeDesc =
            new ValueStateDescriptor<>("lastRetrainTime", Long.class);
        lastRetrainTime = getRuntimeContext().getState(retrainTimeDesc);
    }

    @Override
    public void processElement(RiskFeatureExtractor.RiskOrderData order,
                               Context ctx,
                               Collector<RiskResult> out) throws Exception {

        if (order.ip != null && !order.ip.isEmpty()) {
            Long currentIpCount = ipCountState.get(order.ip);
            if (currentIpCount == null) currentIpCount = 0L;
            ipCountState.put(order.ip, currentIpCount + 1);
        }

        if (order.deviceId != null && !order.deviceId.isEmpty()) {
            Long currentDeviceCount = deviceCountState.get(order.deviceId);
            if (currentDeviceCount == null) currentDeviceCount = 0L;
            deviceCountState.put(order.deviceId, currentDeviceCount + 1);
        }

        double[] features = featureExtractor.extractFeatures(order);

        List<double[]> samples = trainingSamplesState.value();
        if (samples == null) {
            samples = new ArrayList<>();
        }
        if (samples.size() < TRAINING_SAMPLE_SIZE * 2) {
            samples.add(features);
            trainingSamplesState.update(samples);
        }

        Long lastRetrain = lastRetrainTime.value();
        long currentTime = System.currentTimeMillis();
        if (lastRetrain == null || currentTime - lastRetrain > RETRAIN_INTERVAL) {
            if (samples.size() >= TRAINING_SAMPLE_SIZE / 2) {
                trainForest(samples);
                lastRetrainTime.update(currentTime);
            }
        }

        SimplifiedIsolationForest forest = forestState.value();
        double anomalyScore = 0.0;
        if (forest != null) {
            anomalyScore = forest.anomalyScore(features);
        }

        long ipFrequency = order.ip != null ?
            ipCountState.getOrDefault(order.ip, 0L) : 0;
        long deviceFrequency = order.deviceId != null ?
            deviceCountState.getOrDefault(order.deviceId, 0L) : 0;

        double finalScore = calculateFinalScore(anomalyScore, ipFrequency, deviceFrequency);

        List<String> reasons = new ArrayList<>();
        if (finalScore >= ANOMALY_THRESHOLD) {
            reasons = featureExtractor.getRiskReasons(features, 1.5);
            if (ipFrequency > 5) {
                reasons.add("IP高频访问(" + ipFrequency + "次)");
            }
            if (deviceFrequency > 5) {
                reasons.add("设备高频访问(" + deviceFrequency + "次)");
            }
        }

        Map<String, Double> featureScores = featureExtractor.getFeatureScores(features);

        RiskResult result = new RiskResult();
        result.orderId = order.orderId;
        result.userId = order.userId;
        result.anomalyScore = finalScore;
        result.isAnomaly = finalScore >= ANOMALY_THRESHOLD;
        result.riskLevel = getRiskLevel(finalScore);
        result.riskReasons = reasons;
        result.featureScores = featureScores;
        result.ipFrequency = ipFrequency;
        result.deviceFrequency = deviceFrequency;
        result.detectTime = currentTime;
        result.ip = order.ip;
        result.deviceId = order.deviceId;
        result.province = order.province;
        result.amount = order.amount;
        result.category = order.category;

        out.collect(result);
    }

    private void trainForest(List<double[]> samples) throws Exception {
        if (samples.size() < 100) return;

        SimplifiedIsolationForest forest = new SimplifiedIsolationForest(NUM_TREES, MAX_DEPTH, Math.min(samples.size(), 500));
        forest.train(samples);
        forestState.update(forest);

        if (samples.size() > TRAINING_SAMPLE_SIZE * 2) {
            Collections.shuffle(samples);
            trainingSamplesState.update(samples.subList(0, TRAINING_SAMPLE_SIZE));
        }
    }

    private double calculateFinalScore(double anomalyScore, long ipFreq, long deviceFreq) {
        double ipScore = Math.min(ipFreq / 10.0, 1.0);
        double deviceScore = Math.min(deviceFreq / 10.0, 1.0);

        double combinedScore = anomalyScore * 0.5 + ipScore * 0.3 + deviceScore * 0.2;
        return Math.min(combinedScore, 1.0);
    }

    private String getRiskLevel(double score) {
        if (score >= 0.9) return "极高";
        if (score >= 0.8) return "高";
        if (score >= 0.7) return "中";
        if (score >= 0.5) return "低";
        return "正常";
    }
}
