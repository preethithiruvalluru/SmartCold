package com.smartcold.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.smartcold.dto.MqttDtos.*;
import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves what devices report besides readings: cooling switches, connection and accepted settings. */
@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class DeviceMessageService {

    private final DeviceRepository devices;
    private final DeviceStatusRepository statuses;
    private final CoolingLogRepository coolingLogs;
    private final ShipmentRepository shipments;
    private final AlertEngine alertEngine;

    @Transactional(readOnly = true)
    public ReadingSource registeredSource(String deviceUid) {
        return find(deviceUid).getSourceType();
    }

    /** Each switch has its own message, so switches made during an internet failure are saved too. */
    public void coolingSwitched(String deviceUid, CoolingEventMessage event, ReadingSource source, Long userId) {
        Device device = find(deviceUid);
        if (coolingLogs.existsByDeviceIdAndMessageId(device.getId(), event.messageId())) {
            return;
        }
        Instant time = event.recordedAt().truncatedTo(ChronoUnit.MILLIS);
        if (time.isAfter(Instant.now().plusSeconds(300))) {
            throw ApiException.badRequest("recordedAt is in the future. Check the device clock.");
        }
        Long unitId = device.getStorageUnit().getId();
        CoolingLog log = new CoolingLog();
        log.setMessageId(event.messageId());
        log.setDeviceId(device.getId());
        log.setStorageUnitId(unitId);
        log.setShipmentId(shipments.findInUnitAt(unitId, time, Limit.of(1)).stream().findFirst()
                .map(Shipment::getId).orElse(null));
        log.setAction(event.action());
        log.setControlMode(event.mode());
        log.setReason(event.reason());
        BigDecimal temperature = event.temperatureC();
        log.setTemperatureC(temperature == null ? null : temperature.setScale(2, RoundingMode.HALF_UP));
        log.setRequestedByUserId(userId);
        log.setSource(source);
        log.setOccurredAt(time);
        coolingLogs.save(log);
    }

    /** {@code retained} = an old message the broker had kept, so it is not news. */
    public void connection(String deviceUid, StatusMessage message, boolean retained) {
        Device device = find(deviceUid);
        if (message.firmwareVersion() != null) {
            device.setFirmwareVersion(message.firmwareVersion());
        }
        DeviceStatus status = statuses.findByDeviceId(device.getId()).orElse(null);
        if (status == null || retained && message.online()) {
            return;         // the next reading shows that it is really online
        }
        if (message.online()) {
            status.setConnectivity(DeviceStatus.Connectivity.ONLINE);
            status.setLastSeenAt(Instant.now());
        } else if (status.getConnectivity() == DeviceStatus.Connectivity.ONLINE) {
            status.setConnectivity(DeviceStatus.Connectivity.OFFLINE);
            if (!retained && device.isActive()) {
                alertEngine.deviceOffline(device.getStorageUnit(), Instant.now().truncatedTo(ChronoUnit.MILLIS));
            }
        }
    }

    public void settingsAnswer(String deviceUid, ConfigAckMessage answer) {
        Device device = find(deviceUid);
        if (!answer.applied()) {
            log.warn("{} refused settings version {}: {}", deviceUid, answer.configVersion(), answer.problem());
            return;
        }
        statuses.findByDeviceId(device.getId()).ifPresent(s -> s.setAppliedConfigVersion(answer.configVersion()));
    }

    private Device find(String deviceUid) {
        return devices.findByDeviceUid(deviceUid)
                .orElseThrow(() -> ApiException.notFound("unknown device " + deviceUid));
    }
}
