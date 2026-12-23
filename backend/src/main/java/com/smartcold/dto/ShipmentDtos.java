package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartcold.entity.ReadingSource;
import com.smartcold.entity.Shipment;
import jakarta.validation.constraints.*;

public final class ShipmentDtos {

    private ShipmentDtos() {
    }

    public record ShipmentRequest(
            @NotBlank @Size(max = 30) String shipmentCode,
            @NotNull Long productId,
            @NotNull Long storageUnitId,
            @Min(1) Integer quantity,
            @Size(max = 20) String quantityUnit,
            @Size(max = 120) String origin,
            @Size(max = 120) String destination,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal destinationLat,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal destinationLng,
            Instant expectedEndAt) {
    }

    /** Position values are empty when the unit has no GPS sensor or has not reported yet. */
    public record ShipmentLocation(Long shipmentId, String shipmentCode, String productName, Shipment.Status status,
                                   Long storageUnitId, String storageUnitCode, String origin, String destination,
                                   BigDecimal destinationLat, BigDecimal destinationLng, BigDecimal latitude,
                                   BigDecimal longitude, BigDecimal speedKmph, Instant recordedAt,
                                   ReadingSource source, boolean temperatureViolation) {
    }

    public record StatusRequest(@NotNull Shipment.Status status) {
    }

    public record ShipmentResponse(Long id, String shipmentCode, Long productId, String productName,
                                   Long storageUnitId, String storageUnitCode, Integer quantity,
                                   String quantityUnit, String origin, String destination,
                                   BigDecimal destinationLat, BigDecimal destinationLng, Shipment.Status status,
                                   Instant startedAt, Instant expectedEndAt, Instant endedAt) {
        public static ShipmentResponse from(Shipment s) {
            return new ShipmentResponse(s.getId(), s.getShipmentCode(), s.getProduct().getId(),
                    s.getProduct().getName(), s.getStorageUnit().getId(), s.getStorageUnit().getCode(),
                    s.getQuantity(), s.getQuantityUnit(), s.getOrigin(), s.getDestination(),
                    s.getDestinationLat(), s.getDestinationLng(), s.getStatus(), s.getStartedAt(),
                    s.getExpectedEndAt(), s.getEndedAt());
        }
    }
}
