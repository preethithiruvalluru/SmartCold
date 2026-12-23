package com.smartcold.service;

import java.time.Instant;

import com.smartcold.config.SmartColdProperties;
import com.smartcold.entity.DeviceStatus;
import com.smartcold.repository.DeviceRepository;
import com.smartcold.repository.DeviceStatusRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Every few seconds, marks devices that have gone quiet as OFFLINE. */
@Component
@RequiredArgsConstructor
public class DeviceMonitor {

    private final DeviceStatusRepository statuses;
    private final DeviceRepository devices;
    private final AlertEngine alertEngine;
    private final SmartColdProperties properties;
    private final Instant startedAt = Instant.now();

    @Scheduled(initialDelayString = "${smartcold.device.check-interval-ms}",
            fixedDelayString = "${smartcold.device.check-interval-ms}")
    @Transactional
    public void markSilentDevices() {
        Instant limit = Instant.now().minusSeconds(properties.device().offlineAfterSeconds());
        for (DeviceStatus status : statuses.findByConnectivityAndLastSeenAtBefore(
                DeviceStatus.Connectivity.ONLINE, limit)) {
            status.setConnectivity(DeviceStatus.Connectivity.OFFLINE);
            // Alert only for devices heard since this server started, not for old sample data
            if (status.getLastSeenAt().isAfter(startedAt)) {
                devices.findById(status.getDeviceId()).ifPresent(
                        device -> alertEngine.deviceOffline(device.getStorageUnit(), status.getLastSeenAt()));
            }
        }
    }
}
