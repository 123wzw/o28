package com.realtime.risk;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RiskResult implements Serializable {

    private static final long serialVersionUID = 1L;

    public String orderId;
    public long userId;
    public double anomalyScore;
    public boolean isAnomaly;
    public String riskLevel;
    public List<String> riskReasons;
    public Map<String, Double> featureScores;
    public long ipFrequency;
    public long deviceFrequency;
    public long detectTime;
    public String ip;
    public String deviceId;
    public String province;
    public double amount;
    public String category;

    public RiskResult() {
        this.riskReasons = new ArrayList<>();
        this.featureScores = new HashMap<>();
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"orderId\":\"").append(orderId).append("\",");
        sb.append("\"userId\":").append(userId).append(",");
        sb.append("\"anomalyScore\":").append(String.format("%.4f", anomalyScore)).append(",");
        sb.append("\"isAnomaly\":").append(isAnomaly).append(",");
        sb.append("\"riskLevel\":\"").append(riskLevel).append("\",");
        sb.append("\"riskReasons\":").append(listToJson(riskReasons)).append(",");
        sb.append("\"featureScores\":").append(mapToJson(featureScores)).append(",");
        sb.append("\"ipFrequency\":").append(ipFrequency).append(",");
        sb.append("\"deviceFrequency\":").append(deviceFrequency).append(",");
        sb.append("\"detectTime\":").append(detectTime).append(",");
        sb.append("\"ip\":\"").append(ip != null ? ip : "").append("\",");
        sb.append("\"deviceId\":\"").append(deviceId != null ? deviceId : "").append("\",");
        sb.append("\"province\":\"").append(province != null ? province : "").append("\",");
        sb.append("\"amount\":").append(String.format("%.2f", amount)).append(",");
        sb.append("\"category\":\"").append(category != null ? category : "").append("\"");
        sb.append("}");
        return sb.toString();
    }

    private String listToJson(List<String> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(list.get(i)).append("\"");
        }
        sb.append("]");
        return sb.toString();
    }

    private String mapToJson(Map<String, Double> map) {
        if (map == null || map.isEmpty()) return "{}";
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Double> entry : map.entrySet()) {
            if (!first) sb.append(",");
            sb.append("\"").append(entry.getKey()).append("\":")
              .append(String.format("%.4f", entry.getValue()));
            first = false;
        }
        sb.append("}");
        return sb.toString();
    }
}
