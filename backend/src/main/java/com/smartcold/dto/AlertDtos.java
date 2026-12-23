package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartcold.entity.Alert;

public final class AlertDtos {

    private AlertDtos() {
    }

    public record AlertResponse(Long id, Alert.Type type, Alert.Severity severity, Alert.Status status,
                                Long storageUnitId, String storageUnitCode, Long shipmentId, String shipmentCode,
                                String description, String recommendedAction, BigDecimal triggerValue,
                                BigDecimal limitValue, Instant openedAt, Instant lastSeenAt, Instant resolvedAt,
                                Long resolvedByUserId, Instant emailSentAt) {
        public static AlertResponse from(Alert a) {
            return new AlertResponse(a.getId(), a.getAlertType(), a.getSeverity(), a.getStatus(),
                    a.getStorageUnit().getId(), a.getStorageUnit().getCode(),
                    a.getShipment() == null ? null : a.getShipment().getId(),
                    a.getShipment() == null ? null : a.getShipment().getShipmentCode(),
                    a.getDescription(), a.getRecommendedAction(), a.getTriggerValue(), a.getLimitValue(),
                    a.getOpenedAt(), a.getLastSeenAt(), a.getResolvedAt(), a.getResolvedByUserId(),
                    a.getEmailSentAt());
        }
    }
}
