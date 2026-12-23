package com.smartcold.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.dto.TelemetryDtos.TelemetryResult;
import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves what a device sends, updates its status and runs the alert rules.
 * Used by MQTT (real and simulated devices) and by the "Send test reading" button.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TelemetryService {

    private final DeviceRepository devices;
    private final SensorRepository sensors;
    private final DeviceStatusRepository statuses;
    private final ShipmentRepository shipments;
    private final TemperatureReadingRepository temperatures;
    private final HumidityReadingRepository humidities;
    private final GpsLocationRepository gpsLocations;
    private final CoolingLogRepository coolingLogs;
    private final AlertRepository alerts;
    private final AlertEngine alertEngine;
    private final StorageUnitRepository units;
    private final ApplicationEventPublisher events;

    /**
     * @param noteSwitches true when the device does not send its own cooling events (the test button)
     */
    public TelemetryResult ingest(TelemetryRequest message, ReadingSource source, boolean noteSwitches) {
        Device device = devices.findByDeviceUid(message.deviceId())
                .orElseThrow(() -> ApiException.notFound("Unknown device: " + message.deviceId()));
        if (!device.isActive()) {
            throw ApiException.conflict("This device is switched off in Device Management");
        }
        Instant time = message.recordedAt().truncatedTo(ChronoUnit.MILLIS);
        if (time.isAfter(Instant.now().plusSeconds(300))) {
            throw ApiException.badRequest("recordedAt is in the future. Check the device clock.");
        }
        StorageUnit unit = device.getStorageUnit();
        List<Sensor> fitted = sensors.findByDeviceIdOrderById(device.getId());
        Sensor temperatureSensor = sensor(fitted, Sensor.Type.TEMPERATURE);
        Sensor humiditySensor = sensor(fitted, Sensor.Type.HUMIDITY);
        Sensor gpsSensor = sensor(fitted, Sensor.Type.GPS);

        BigDecimal temperature = usableTemperature(message);

        if (alreadyStored(message.messageId(), temperatureSensor, humiditySensor)) {
            return new TelemetryResult(true, openAlerts(unit));
        }

        // "Late" = older than what we already have, e.g. uploaded after the device was offline
        boolean late = temperatures.existsByStorageUnitIdAndRecordedAtAfter(unit.getId(), time);
        Shipment shipment = shipments.findInUnitAt(unit.getId(), time, Limit.of(1)).stream().findFirst().orElse(null);
        Long shipmentId = shipment == null ? null : shipment.getId();

        if (temperature != null && temperatureSensor != null) {
            TemperatureReading reading = new TemperatureReading();
            reading.setMessageId(message.messageId());
            reading.setSensorId(temperatureSensor.getId());
            reading.setStorageUnitId(unit.getId());
            reading.setShipmentId(shipmentId);
            reading.setTemperatureC(temperature);
            reading.setCoolingOn(message.coolingOn());
            reading.setDoorOpen(message.doorOpen());
            reading.setSource(source);
            reading.setRecordedAt(time);
            temperatures.save(reading);
        }
        if (message.humidityPct() != null && humiditySensor != null) {
            HumidityReading reading = new HumidityReading();
            reading.setMessageId(message.messageId());
            reading.setSensorId(humiditySensor.getId());
            reading.setStorageUnitId(unit.getId());
            reading.setShipmentId(shipmentId);
            reading.setHumidityPct(message.humidityPct().setScale(2, RoundingMode.HALF_UP));
            reading.setSource(source);
            reading.setRecordedAt(time);
            humidities.save(reading);
        }
        if (message.gps() != null && gpsSensor != null
                && !gpsLocations.existsBySensorIdAndMessageId(gpsSensor.getId(), message.messageId())) {
            GpsLocation location = new GpsLocation();
            location.setMessageId(message.messageId());
            location.setSensorId(gpsSensor.getId());
            location.setStorageUnitId(unit.getId());
            location.setShipmentId(shipmentId);
            location.setLatitude(message.gps().latitude().setScale(6, RoundingMode.HALF_UP));
            location.setLongitude(message.gps().longitude().setScale(6, RoundingMode.HALF_UP));
            location.setSpeedKmph(message.gps().speedKmph() == null ? null
                    : message.gps().speedKmph().setScale(1, RoundingMode.HALF_UP));
            location.setSource(source);
            location.setRecordedAt(time);
            gpsLocations.save(location);
        }

        if (late) {
            touch(device);
            alertEngine.evaluateLate(unit, shipment, temperature, time);
        } else {
            updateStatus(device, message, temperatureSensor, temperature, shipmentId, source, time,
                    noteSwitches);
            checkSettings(unit, message);
            alertEngine.evaluate(unit, shipment, message, temperature, time);
        }
        return new TelemetryResult(false, openAlerts(unit));
    }

    /** Returns null for a failed sensor, including the DS18B20 error values -127 and 85. */
    static BigDecimal usableTemperature(TelemetryRequest message) {
        BigDecimal value = message.temperatureC();
        if (!message.sensorOk() || value == null
                || value.compareTo(BigDecimal.valueOf(-55)) < 0 || value.compareTo(BigDecimal.valueOf(85)) >= 0) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private boolean alreadyStored(String messageId, Sensor temperature, Sensor humidity) {
        return (temperature != null && temperatures.existsBySensorIdAndMessageId(temperature.getId(), messageId))
                || (humidity != null && humidities.existsBySensorIdAndMessageId(humidity.getId(), messageId));
    }

    private DeviceStatus touch(Device device) {
        DeviceStatus status = statuses.findByDeviceId(device.getId()).orElseGet(() -> {
            DeviceStatus created = new DeviceStatus();
            created.setDeviceId(device.getId());
            return created;
        });
        status.setConnectivity(DeviceStatus.Connectivity.ONLINE);
        status.setLastSeenAt(Instant.now());
        return statuses.save(status);
    }

    private void updateStatus(Device device, TelemetryRequest message, Sensor temperatureSensor,
                              BigDecimal temperature, Long shipmentId, ReadingSource source, Instant time,
                              boolean noteSwitches) {
        DeviceStatus status = touch(device);
        boolean switched = status.getCoolingOn() == null || !status.getCoolingOn().equals(message.coolingOn());

        status.setMainsPower(message.mainsPower());
        status.setSensorOk(temperature != null);
        status.setDoorOpen(message.doorOpen());
        status.setCoolingOn(message.coolingOn());
        status.setControlMode(message.mode());
        if (message.configVersion() != null) {
            status.setAppliedConfigVersion(message.configVersion());
        }
        if (temperatureSensor != null && temperatureSensor.getStatus() != Sensor.Status.DISABLED) {
            temperatureSensor.setStatus(temperature == null ? Sensor.Status.FAULT : Sensor.Status.OK);
        }

        if (noteSwitches && switched && !coolingLogs.existsByDeviceIdAndMessageId(device.getId(), message.messageId())) {
            CoolingLog log = new CoolingLog();
            log.setMessageId(message.messageId());
            log.setDeviceId(device.getId());
            log.setStorageUnitId(device.getStorageUnit().getId());
            log.setShipmentId(shipmentId);
            log.setAction(message.coolingOn() ? CoolingLog.Action.ON : CoolingLog.Action.OFF);
            log.setControlMode(message.mode());
            log.setReason(switch (message.mode()) {
                case AUTO -> "THERMOSTAT";
                case MANUAL -> "MANUAL";
                case SAFE -> "SENSOR_FAILURE_CYCLE";
            });
            log.setTemperatureC(temperature);
            log.setSource(source);
            log.setOccurredAt(time);
            coolingLogs.save(log);
        }
    }

    /**
     * Compares the settings on the device with ours. An old version gets the settings again. With the newest
     * version, the device decides the mode: it leaves manual mode by itself after 15 minutes or a restart.
     */
    private void checkSettings(StorageUnit unit, TelemetryRequest message) {
        if (message.configVersion() == null) {
            return;
        }
        if (message.configVersion() != unit.getConfigVersion()) {
            events.publishEvent(new UnitSettingsChanged(unit.getId(), true));
        } else if (message.mode() != ControlMode.SAFE && message.mode() != unit.getControlMode()
                && units.followDeviceMode(unit.getId(), unit.getConfigVersion(), message.mode()) == 1) {
            events.publishEvent(new UnitSettingsChanged(unit.getId(), false));
        }
    }

    private List<String> openAlerts(StorageUnit unit) {
        return java.util.Arrays.stream(Alert.Type.values())
                .filter(type -> !alerts.findByStatusAndAlertTypeAndStorageUnitId(
                        Alert.Status.OPEN, type, unit.getId()).isEmpty())
                .map(Enum::name)
                .toList();
    }

    private static Sensor sensor(List<Sensor> fitted, Sensor.Type type) {
        return fitted.stream()
                .filter(s -> s.getSensorType() == type && s.getStatus() != Sensor.Status.DISABLED)
                .findFirst().orElse(null);
    }
}
