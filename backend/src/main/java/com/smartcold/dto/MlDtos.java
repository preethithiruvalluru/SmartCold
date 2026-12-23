package com.smartcold.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.smartcold.entity.Product;
import com.smartcold.entity.SpoilagePrediction;

/** What the backend and the prediction service (ml-model/api.py) send to each other. */
public final class MlDtos {

    private MlDtos() {
    }

    /** The history of one shipment. Each point is [seconds since the start, value], oldest first. */
    public record MlRequest(Product.Category category, BigDecimal minTempC, BigDecimal maxTempC,
                            BigDecimal minHumidityPct, BigDecimal maxHumidityPct, double storageHours,
                            long sliceSeconds, List<List<Number>> temperatures, List<List<Number>> humidities) {
    }

    /** {@code effects}: how much of the score each problem explains. {@code knownHours}: hours with readings. */
    public record MlAnswer(BigDecimal riskScore, SpoilagePrediction.RiskLevel riskLevel, String explanation,
                           Map<String, Object> features, Map<String, Double> effects, double knownHours,
                           String modelVersion, boolean demo) {
    }
}
