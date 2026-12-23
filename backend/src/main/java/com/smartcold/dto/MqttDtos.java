package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartcold.entity.ControlMode;
import com.smartcold.entity.CoolingLog;
import com.smartcold.entity.StorageUnit;
import jakarta.validation.constraints.*;

/** The messages exchanged with the devices over MQTT. Readings use TelemetryDtos.TelemetryRequest. */
public final class MqttDtos {

    private MqttDtos() {
    }

    /** Device to server: the cooling was switched. */
    public record CoolingEventMessage(
            @NotBlank @Size(max = 64) String messageId,
            @NotNull Instant recordedAt,
            @NotNull CoolingLog.Action action,
            @NotNull ControlMode mode,
            @NotBlank @Pattern(regexp = "[A-Z_]{1,40}") String reason,
            BigDecimal temperatureC,
            @Size(max = 40) String requestId) {
    }

    /** Device to server: the answer to a manual ON or OFF request. */
    public record CommandResultMessage(@NotBlank @Size(max = 40) String requestId, @NotNull Boolean accepted,
                                       String reason, Integer waitSeconds) {
    }

    /** Device to server: connected or not. The broker sends "offline" for a device that disappears. */
    public record StatusMessage(@NotNull Boolean online, @Size(max = 20) String firmwareVersion) {
    }

    /** Device to server: whether new settings are in use. */
    public record ConfigAckMessage(@NotNull Integer configVersion, @NotNull Boolean applied, String problem) {
    }

    /** Server to device: the settings of the storage unit. */
    public record ConfigMessage(int configVersion, ControlMode mode, BigDecimal minTempC, BigDecimal maxTempC,
                                BigDecimal targetTempC, BigDecimal coolOnTempC, BigDecimal coolOffTempC,
                                int minOnSeconds, int minOffSeconds, int recoveryTimeoutSeconds,
                                int doorOpenAlertSeconds) {
        public static ConfigMessage from(StorageUnit u) {
            return new ConfigMessage(u.getConfigVersion(), u.getControlMode(), u.getMinTempC(), u.getMaxTempC(),
                    u.getTargetTempC(), u.getCoolOnTempC(), u.getCoolOffTempC(), u.getMinOnSeconds(),
                    u.getMinOffSeconds(), u.getRecoveryTimeoutSeconds(), u.getDoorOpenAlertSeconds());
        }
    }

    /** Server to device: a person asks for cooling ON or OFF. The device decides whether it is allowed. */
    public record CommandMessage(String requestId, CoolingLog.Action action, long expiresAt) {
    }
}
