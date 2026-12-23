package com.smartcold.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.entity.*;
import com.smartcold.repository.AlertRepository;
import com.smartcold.repository.TemperatureReadingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens and closes alerts from device data.
 * There is only one OPEN alert per problem; new readings update it.
 * Live problems close by themselves when they stop. A shipment violation and a high spoilage risk stay open
 * until a person resolves them, because the goods must be checked even after the temperature recovers.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AlertEngine {

    private final AlertRepository alerts;
    private final TemperatureReadingRepository temperatures;

    /** For the newest reading of a unit. {@code temperature} is null when the sensor gave no usable value. */
    public void evaluate(StorageUnit unit, Shipment shipment, TelemetryRequest message, BigDecimal temperature,
                         Instant time) {
        resolve(Alert.Type.DEVICE_OFFLINE, unit);
        checkSensor(unit, shipment, temperature, time);
        checkPower(unit, shipment, message.mainsPower(), time);
        if (temperature != null) {
            checkLimits(unit, shipment, temperature, time);
            checkCooling(unit, shipment, temperature, message.coolingOn(), time);
            checkShipment(shipment, unit, temperature, time);
        }
        checkHumidity(unit, shipment, message.humidityPct(), time);
        checkDoor(unit, shipment, message.doorOpen(), time);
    }

    /** For readings uploaded late (device was offline): only record that the goods left their range. */
    public void evaluateLate(StorageUnit unit, Shipment shipment, BigDecimal temperature, Instant time) {
        if (temperature != null) {
            checkShipment(shipment, unit, temperature, time);
        }
    }

    public void deviceOffline(StorageUnit unit, Instant lastSeen) {
        raise(Alert.Type.DEVICE_OFFLINE, Alert.Severity.WARNING, unit, null,
                unit.getCode() + " stopped sending data.",
                "Check the device's power and Wi-Fi. The ESP32 keeps controlling cooling on its own.",
                null, null, lastSeen);
    }

    /**
     * Only the change to HIGH opens an alert. The damage does not go away, so without this rule an alert
     * that a person has resolved would come back a few minutes later.
     */
    public void spoilageRisk(SpoilagePrediction prediction, boolean wasHigh, Instant time) {
        Shipment shipment = prediction.getShipment();
        List<Alert> open = alerts.findByStatusAndAlertTypeAndStorageUnitId(Alert.Status.OPEN,
                        Alert.Type.HIGH_SPOILAGE_RISK, shipment.getStorageUnit().getId()).stream()
                .filter(a -> a.getShipment() != null && a.getShipment().getId().equals(shipment.getId())).toList();
        if (prediction.getRiskLevel() != SpoilagePrediction.RiskLevel.HIGH) {
            open.forEach(this::close);
        } else if (!wasHigh || !open.isEmpty()) {
            raise(Alert.Type.HIGH_SPOILAGE_RISK, Alert.Severity.CRITICAL, shipment.getStorageUnit(), shipment,
                    "The model estimates a high spoilage risk for shipment " + shipment.getShipmentCode() + " ("
                            + shipment.getProduct().getName() + ")."
                            + (prediction.isDemo() ? " Demonstration result." : ""),
                    "Hold the shipment and ask a qualified person to check it. The page Spoilage risk shows the reasons.",
                    null, null, time);
        }
    }

    /** {@code findings} is empty when the cooling unit works as usual. */
    public void maintenance(StorageUnit unit, List<String> findings, Instant time) {
        if (findings.isEmpty()) {
            resolve(Alert.Type.MAINTENANCE, unit);
        } else {
            raise(Alert.Type.MAINTENANCE, Alert.Severity.WARNING, unit, null,
                    "The cooling of " + unit.getCode() + " may need an inspection. " + String.join(" ", findings),
                    "Check the door seal, the fan, the filter and the cooling unit. Then resolve this alert.",
                    null, null, time);
        }
    }

    private void checkSensor(StorageUnit unit, Shipment shipment, BigDecimal temperature, Instant time) {
        if (temperature == null) {
            raise(Alert.Type.SENSOR_FAILURE, Alert.Severity.CRITICAL, unit, shipment,
                    "Temperature sensor of " + unit.getCode() + " is not giving a usable value.",
                    "Check the sensor wiring or replace the sensor. Measure with a separate thermometer meanwhile.",
                    null, null, time);
        } else {
            resolve(Alert.Type.SENSOR_FAILURE, unit);
        }
    }

    private void checkPower(StorageUnit unit, Shipment shipment, boolean mainsPower, Instant time) {
        if (!mainsPower) {
            raise(Alert.Type.POWER_FAILURE, Alert.Severity.CRITICAL, unit, shipment,
                    "Mains power failed at " + unit.getCode() + ".",
                    "Restore power or start backup cooling. Keep the door closed.", null, null, time);
        } else {
            resolve(Alert.Type.POWER_FAILURE, unit);
        }
    }

    private void checkLimits(StorageUnit unit, Shipment shipment, BigDecimal temperature, Instant time) {
        if (temperature.compareTo(unit.getMaxTempC()) > 0) {
            raise(Alert.Type.HIGH_TEMPERATURE, Alert.Severity.CRITICAL, unit, shipment,
                    unit.getCode() + " is above " + LimitRules.celsius(unit.getMaxTempC()) + ".",
                    "Check that the door is closed and cooling is running. Inspect the goods.",
                    temperature, unit.getMaxTempC(), time);
        } else {
            resolve(Alert.Type.HIGH_TEMPERATURE, unit);
        }
        if (temperature.compareTo(unit.getMinTempC()) < 0) {
            raise(Alert.Type.LOW_TEMPERATURE, Alert.Severity.CRITICAL, unit, shipment,
                    unit.getCode() + " is below " + LimitRules.celsius(unit.getMinTempC()) + ".",
                    "Stop cooling and check the thermostat. Inspect the goods for freezing damage.",
                    temperature, unit.getMinTempC(), time);
        } else {
            resolve(Alert.Type.LOW_TEMPERATURE, unit);
        }
    }

    /** Cooling has been ON with the temperature above the limit for too long. */
    private void checkCooling(StorageUnit unit, Shipment shipment, BigDecimal temperature, boolean coolingOn,
                              Instant time) {
        if (temperature.compareTo(unit.getMaxTempC()) <= 0) {
            resolve(Alert.Type.COOLING_FAILURE, unit);
            return;
        }
        if (!coolingOn) {
            return;
        }
        Instant lastGood = temperatures.lastTimeNotStrugglingToCool(unit.getId(), time, unit.getMaxTempC());
        Instant since = (lastGood == null
                ? temperatures.findFirstByStorageUnitIdOrderByRecordedAtAsc(unit.getId())
                : temperatures.findFirstByStorageUnitIdAndRecordedAtAfterOrderByRecordedAtAsc(unit.getId(), lastGood))
                .map(TemperatureReading::getRecordedAt).orElse(time);
        if (Duration.between(since, time).getSeconds() >= unit.getRecoveryTimeoutSeconds()) {
            raise(Alert.Type.COOLING_FAILURE, Alert.Severity.CRITICAL, unit, shipment,
                    "Cooling is running at " + unit.getCode() + " but the temperature is not recovering.",
                    "Move goods to backup cold storage and get the cooling unit serviced.",
                    temperature, unit.getMaxTempC(), time);
        }
    }

    private void checkShipment(Shipment shipment, StorageUnit unit, BigDecimal temperature, Instant time) {
        if (shipment == null) {
            return;
        }
        Product product = shipment.getProduct();
        boolean high = temperature.compareTo(product.getMaxTempC()) > 0;
        boolean low = temperature.compareTo(product.getMinTempC()) < 0;
        if (high || low) {
            raise(Alert.Type.SHIPMENT_VIOLATION, Alert.Severity.CRITICAL, unit, shipment,
                    "Shipment " + shipment.getShipmentCode() + " (" + product.getName() + ") left its range of "
                            + LimitRules.celsius(product.getMinTempC()) + " to "
                            + LimitRules.celsius(product.getMaxTempC()) + ".",
                    "Hold the shipment and ask a qualified person to decide whether it can be used.",
                    temperature, high ? product.getMaxTempC() : product.getMinTempC(), time);
        }
    }

    private void checkHumidity(StorageUnit unit, Shipment shipment, BigDecimal humidity, Instant time) {
        if (humidity == null) {
            return;
        }
        if (UnitStatusService.outside(humidity, unit.getMinHumidityPct(), unit.getMaxHumidityPct())) {
            boolean dry = unit.getMinHumidityPct() != null && humidity.compareTo(unit.getMinHumidityPct()) < 0;
            raise(Alert.Type.ABNORMAL_HUMIDITY, Alert.Severity.WARNING, unit, shipment,
                    "Humidity at " + unit.getCode() + " is " + (dry ? "too low." : "too high."),
                    "Check the door seal and the humidifier or drain.",
                    humidity, dry ? unit.getMinHumidityPct() : unit.getMaxHumidityPct(), time);
        } else {
            resolve(Alert.Type.ABNORMAL_HUMIDITY, unit);
        }
    }

    private void checkDoor(StorageUnit unit, Shipment shipment, boolean doorOpen, Instant time) {
        if (!doorOpen) {
            resolve(Alert.Type.DOOR_OPEN, unit);
            return;
        }
        Instant lastClosed = temperatures.lastDoorClosed(unit.getId(), time);
        Instant openSince = (lastClosed == null
                ? temperatures.findFirstByStorageUnitIdOrderByRecordedAtAsc(unit.getId())
                : temperatures.findFirstByStorageUnitIdAndRecordedAtAfterOrderByRecordedAtAsc(unit.getId(), lastClosed))
                .map(TemperatureReading::getRecordedAt).orElse(time);
        if (Duration.between(openSince, time).getSeconds() >= unit.getDoorOpenAlertSeconds()) {
            raise(Alert.Type.DOOR_OPEN, Alert.Severity.WARNING, unit, shipment,
                    "The door of " + unit.getCode() + " has been open too long.",
                    "Close the door and check the temperature.", null, null, time);
        }
    }

    private void raise(Alert.Type type, Alert.Severity severity, StorageUnit unit, Shipment shipment,
                       String description, String action, BigDecimal value, BigDecimal limit, Instant time) {
        Long shipmentId = shipment == null ? null : shipment.getId();
        Alert existing = null;
        for (Alert open : alerts.findByStatusAndAlertTypeAndStorageUnitId(Alert.Status.OPEN, type, unit.getId())) {
            Long openShipmentId = open.getShipment() == null ? null : open.getShipment().getId();
            if (Objects.equals(openShipmentId, shipmentId)) {
                existing = open;
            } else if (type != Alert.Type.SHIPMENT_VIOLATION && type != Alert.Type.HIGH_SPOILAGE_RISK) {
                close(open);
            }
        }
        if (existing != null) {
            if (time.isAfter(existing.getLastSeenAt())) {
                existing.setLastSeenAt(time);
            }
            if (value != null && limit != null && (existing.getTriggerValue() == null
                    || value.subtract(limit).abs().compareTo(existing.getTriggerValue().subtract(limit).abs()) > 0)) {
                existing.setTriggerValue(value);     // remember the worst value
            }
            return;
        }
        Alert alert = new Alert();
        alert.setAlertType(type);
        alert.setSeverity(severity);
        alert.setStorageUnit(unit);
        alert.setShipment(shipment);
        alert.setDescription(description);
        alert.setRecommendedAction(action);
        alert.setTriggerValue(value);
        alert.setLimitValue(limit);
        alert.setOpenedAt(time);
        alert.setLastSeenAt(time);
        alerts.save(alert);
    }

    private void resolve(Alert.Type type, StorageUnit unit) {
        alerts.findByStatusAndAlertTypeAndStorageUnitId(Alert.Status.OPEN, type, unit.getId()).forEach(this::close);
    }

    private void close(Alert alert) {
        alert.setStatus(Alert.Status.RESOLVED);
        alert.setResolvedAt(Instant.now());
    }
}
