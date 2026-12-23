package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonRawValue;
import com.smartcold.entity.*;

/** History points for graphs and maps. "source" tells whether a value is real, simulated or sample. */
public final class ReadingDtos {

    private ReadingDtos() {
    }

    public record TemperaturePoint(Instant recordedAt, BigDecimal temperatureC, boolean coolingOn, boolean doorOpen,
                                   ReadingSource source) {
        public static TemperaturePoint from(TemperatureReading r) {
            return new TemperaturePoint(r.getRecordedAt(), r.getTemperatureC(), r.isCoolingOn(), r.isDoorOpen(),
                    r.getSource());
        }
    }

    public record HumidityPoint(Instant recordedAt, BigDecimal humidityPct, ReadingSource source) {
        public static HumidityPoint from(HumidityReading r) {
            return new HumidityPoint(r.getRecordedAt(), r.getHumidityPct(), r.getSource());
        }
    }

    public record GpsPoint(Instant recordedAt, BigDecimal latitude, BigDecimal longitude, BigDecimal speedKmph,
                           ReadingSource source) {
        public static GpsPoint from(GpsLocation g) {
            return new GpsPoint(g.getRecordedAt(), g.getLatitude(), g.getLongitude(), g.getSpeedKmph(),
                    g.getSource());
        }
    }

    public record CoolingEvent(Instant occurredAt, CoolingLog.Action action, ControlMode controlMode, String reason,
                               BigDecimal temperatureC, ReadingSource source) {
        public static CoolingEvent from(CoolingLog c) {
            return new CoolingEvent(c.getOccurredAt(), c.getAction(), c.getControlMode(), c.getReason(),
                    c.getTemperatureC(), c.getSource());
        }
    }

    public record PredictionResponse(Long id, Long shipmentId, String shipmentCode,
                                     SpoilagePrediction.RiskLevel riskLevel, BigDecimal riskScore,
                                     String explanation, String modelVersion, boolean demo, Instant predictedAt,
                                     String disclaimer, @JsonRawValue String details) {
        public static PredictionResponse from(SpoilagePrediction p) {
            return new PredictionResponse(p.getId(), p.getShipment().getId(), p.getShipment().getShipmentCode(),
                    p.getRiskLevel(), p.getRiskScore(), p.getExplanation(), p.getModelVersion(), p.isDemo(),
                    p.getPredictedAt(),
                    "An estimate from limited sensor data. It does not prove that the product is safe.",
                    p.getInputFeatures());
        }
    }
}
