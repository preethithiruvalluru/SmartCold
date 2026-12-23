package com.smartcold.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.smartcold.dto.UnitDtos.Level;
import com.smartcold.dto.UnitDtos.UnitResponse;
import com.smartcold.dto.UnitDtos.UnitStatus;
import com.smartcold.entity.*;
import com.smartcold.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Works out the colour of a unit: green NORMAL, orange WARNING, red CRITICAL. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UnitStatusService {

    private final TemperatureReadingRepository temperatures;
    private final HumidityReadingRepository humidities;
    private final DeviceRepository devices;
    private final DeviceStatusRepository statuses;
    private final ShipmentRepository shipments;
    private final AlertRepository alerts;

    public UnitStatus statusOf(StorageUnit unit) {
        TemperatureReading temp = temperatures.findFirstByStorageUnitIdOrderByRecordedAtDesc(unit.getId())
                .orElse(null);
        HumidityReading humidity = humidities.findFirstByStorageUnitIdOrderByRecordedAtDesc(unit.getId())
                .orElse(null);
        Device device = devices.findByStorageUnitId(unit.getId()).orElse(null);
        DeviceStatus status = device == null ? null : statuses.findByDeviceId(device.getId()).orElse(null);
        String shipmentCode = shipments.findFirstByStorageUnitIdAndStatusIn(unit.getId(),
                        List.of(Shipment.Status.IN_TRANSIT, Shipment.Status.IN_STORAGE))
                .map(Shipment::getShipmentCode).orElse(null);
        boolean coolingFailed = !alerts.findByStatusAndAlertTypeAndStorageUnitId(
                Alert.Status.OPEN, Alert.Type.COOLING_FAILURE, unit.getId()).isEmpty();

        // After a sensor failure the last stored value is old, so it must not look like the temperature now
        boolean sensorFailed = status != null && Boolean.FALSE.equals(status.getSensorOk());
        BigDecimal temperature = temp == null || sensorFailed ? null : temp.getTemperatureC();

        List<String> reasons = new ArrayList<>();
        Level level = judge(unit, temperature,
                humidity == null ? null : humidity.getHumidityPct(), status, coolingFailed, reasons);

        return new UnitStatus(UnitResponse.from(unit), level, reasons,
                temperature,
                humidity == null ? null : humidity.getHumidityPct(),
                status == null ? null : status.getCoolingOn(),
                status == null ? null : status.getDoorOpen(),
                status == null ? null : status.getMainsPower(),
                status == null ? null : status.getSensorOk(),
                device == null ? null : device.getDeviceUid(),
                status == null ? "OFFLINE" : status.getConnectivity().name(),
                status == null ? null : status.getLastSeenAt(),
                temp == null ? null : temp.getRecordedAt(),
                temp == null ? null : temp.getSource(),
                status == null ? null : status.getAppliedConfigVersion(),
                shipmentCode);
    }

    /** The colour rules, kept free of database code so they can be unit tested. */
    static Level judge(StorageUnit unit, BigDecimal temperature, BigDecimal humidity, DeviceStatus status,
                       boolean coolingFailed, List<String> reasons) {
        boolean critical = false;
        boolean warning = false;

        if (status != null && Boolean.FALSE.equals(status.getSensorOk())) {
            critical = true;
            reasons.add("Temperature sensor failed");
        }
        if (status != null && Boolean.FALSE.equals(status.getMainsPower())) {
            critical = true;
            reasons.add("Mains power is off");
        }
        if (coolingFailed) {
            critical = true;
            reasons.add("Cooling is not bringing the temperature down");
        }
        if (temperature != null) {
            BigDecimal margin = unit.getWarningMarginC();
            if (temperature.compareTo(unit.getMaxTempC()) > 0) {
                critical = true;
                reasons.add("Temperature above the limit");
            } else if (temperature.compareTo(unit.getMinTempC()) < 0) {
                critical = true;
                reasons.add("Temperature below the limit");
            } else if (temperature.compareTo(unit.getMaxTempC().subtract(margin)) > 0) {
                warning = true;
                reasons.add("Close to the upper limit");
            } else if (temperature.compareTo(unit.getMinTempC().add(margin)) < 0) {
                warning = true;
                reasons.add("Close to the lower limit");
            }
        }
        if (humidity != null && outside(humidity, unit.getMinHumidityPct(), unit.getMaxHumidityPct())) {
            warning = true;
            reasons.add("Humidity outside the range");
        }
        if (status != null && Boolean.TRUE.equals(status.getDoorOpen())) {
            warning = true;
            reasons.add("Door is open");
        }

        if (critical) {
            return Level.CRITICAL;
        }
        if (temperature == null) {
            return Level.NO_DATA;
        }
        return warning ? Level.WARNING : Level.NORMAL;
    }

    static boolean outside(BigDecimal value, BigDecimal min, BigDecimal max) {
        return (min != null && value.compareTo(min) < 0) || (max != null && value.compareTo(max) > 0);
    }
}
