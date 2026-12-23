package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.smartcold.entity.ControlMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** One message from a device. The ESP32 and the simulator send these fields over MQTT. */
public final class TelemetryDtos {

    private TelemetryDtos() {
    }

    public record Gps(
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @DecimalMin("0") @DecimalMax("300") BigDecimal speedKmph) {
    }

    public record TelemetryRequest(
            @NotBlank @Size(max = 64) String messageId,
            @NotBlank @Size(max = 40) String deviceId,
            @NotNull Instant recordedAt,
            BigDecimal temperatureC,            // empty when the sensor has failed
            @DecimalMin("0") @DecimalMax("100") BigDecimal humidityPct,
            @NotNull Boolean doorOpen,
            @NotNull Boolean coolingOn,
            @NotNull ControlMode mode,
            @NotNull Boolean mainsPower,
            @NotNull Boolean sensorOk,
            Integer configVersion,
            @Valid Gps gps) {
    }

    public record TelemetryResult(boolean duplicate, List<String> openAlerts) {
    }
}
