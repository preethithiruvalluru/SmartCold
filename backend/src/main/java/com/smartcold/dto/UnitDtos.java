package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.smartcold.entity.ControlMode;
import com.smartcold.entity.CoolingLog;
import com.smartcold.entity.ReadingSource;
import com.smartcold.entity.StorageUnit;
import com.smartcold.service.MaintenanceRules;
import jakarta.validation.constraints.*;

public final class UnitDtos {

    private UnitDtos() {
    }

    public record UnitRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 100) String name,
            @NotNull StorageUnit.Type unitType,
            @Size(max = 200) String locationText,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal minTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal maxTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal targetTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal coolOnTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal coolOffTempC,
            @NotNull @DecimalMin("0") @Digits(integer = 2, fraction = 2) BigDecimal warningMarginC,
            @DecimalMin("0") @DecimalMax("100") BigDecimal minHumidityPct,
            @DecimalMin("0") @DecimalMax("100") BigDecimal maxHumidityPct,
            @NotNull @Min(0) @Max(86400) Integer minOnSeconds,
            @NotNull @Min(0) @Max(86400) Integer minOffSeconds,
            @NotNull @Min(1) @Max(86400) Integer recoveryTimeoutSeconds,
            @NotNull @Min(1) @Max(86400) Integer doorOpenAlertSeconds,
            Boolean active) {
    }

    public record UnitResponse(Long id, String code, String name, StorageUnit.Type unitType, String locationText,
                               BigDecimal minTempC, BigDecimal maxTempC, BigDecimal targetTempC,
                               BigDecimal coolOnTempC, BigDecimal coolOffTempC, BigDecimal warningMarginC,
                               BigDecimal minHumidityPct, BigDecimal maxHumidityPct, int minOnSeconds,
                               int minOffSeconds, int recoveryTimeoutSeconds, int doorOpenAlertSeconds,
                               ControlMode controlMode, int configVersion, boolean active) {
        public static UnitResponse from(StorageUnit u) {
            return new UnitResponse(u.getId(), u.getCode(), u.getName(), u.getUnitType(), u.getLocationText(),
                    u.getMinTempC(), u.getMaxTempC(), u.getTargetTempC(), u.getCoolOnTempC(), u.getCoolOffTempC(),
                    u.getWarningMarginC(), u.getMinHumidityPct(), u.getMaxHumidityPct(), u.getMinOnSeconds(),
                    u.getMinOffSeconds(), u.getRecoveryTimeoutSeconds(), u.getDoorOpenAlertSeconds(),
                    u.getControlMode(), u.getConfigVersion(), u.isActive());
        }
    }

    public enum Level { NORMAL, WARNING, CRITICAL, NO_DATA }

    /** A unit together with what is happening in it now. */
    public record UnitStatus(UnitResponse unit, Level level, List<String> reasons, BigDecimal temperatureC,
                             BigDecimal humidityPct, Boolean coolingOn, Boolean doorOpen, Boolean mainsPower,
                             Boolean sensorOk, String deviceUid, String connectivity, Instant lastSeenAt,
                             Instant lastReadingAt, ReadingSource readingSource, Integer appliedConfigVersion,
                             String activeShipmentCode) {
    }

    /** Result of the maintenance check. The numbers are empty while the system is still learning. */
    public record UnitHealth(Long unitId, String unitCode, String unitName, MaintenanceRules.State state,
                             List<String> findings, int cycles, Double usualOnMinutes, Double recentOnMinutes,
                             Double usualSpeed, Double recentSpeed) {
        public static UnitHealth of(StorageUnit unit, MaintenanceRules.Health h) {
            return new UnitHealth(unit.getId(), unit.getCode(), unit.getName(), h.state(), h.findings(), h.cycles(),
                    h.usualOnMinutes(), h.recentOnMinutes(), h.usualSpeed(), h.recentSpeed());
        }
    }

    public record ControlModeRequest(@NotNull ControlMode mode) {
    }

    public record CoolingCommandRequest(@NotNull CoolingLog.Action action) {
    }

    public record CoolingCommandResult(boolean accepted, String message) {
    }
}
