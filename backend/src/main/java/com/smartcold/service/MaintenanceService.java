package com.smartcold.service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import com.smartcold.dto.UnitDtos.UnitHealth;
import com.smartcold.entity.*;
import com.smartcold.repository.*;
import com.smartcold.security.AccessService;
import com.smartcold.service.MaintenanceRules.Health;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checks whether a cooling unit behaves differently than usual, and says so before it fails. */
@Service
@RequiredArgsConstructor
@Transactional
public class MaintenanceService {

    private static final Duration COMPARE = Duration.ofDays(14);
    private static final int MOST_LOGS = 400;

    private final StorageUnitRepository units;
    private final DeviceRepository devices;
    private final CoolingLogRepository coolingLogs;
    private final AlertRepository alerts;
    private final AlertEngine alertEngine;
    private final AccessService access;

    @Scheduled(initialDelayString = "${smartcold.maintenance.check-interval-ms}",
            fixedDelayString = "${smartcold.maintenance.check-interval-ms}")
    public void checkAllUnits() {
        for (Device device : devices.findAllBy()) {
            if (device.isActive() && device.getStorageUnit().isActive()) {
                alertEngine.maintenance(device.getStorageUnit(), healthOf(device).findings(),
                        Instant.now().truncatedTo(ChronoUnit.MILLIS));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<UnitHealth> list() {
        Set<Long> visible = access.unitIds();
        return visible.isEmpty() ? List.of() : devices.findByStorageUnitIdInOrderById(visible).stream()
                .map(d -> UnitHealth.of(d.getStorageUnit(), healthOf(d))).toList();
    }

    private Health healthOf(Device device) {
        StorageUnit unit = device.getStorageUnit();
        Instant now = Instant.now();
        // After new settings or a finished inspection, "usual" is something else. So it learns again.
        Instant start = latest(now.minus(COMPARE), unit.getUpdatedAt(),
                alerts.findFirstByAlertTypeAndStorageUnitIdAndResolvedByUserIdNotNullOrderByResolvedAtDesc(
                        Alert.Type.MAINTENANCE, unit.getId()).map(Alert::getResolvedAt).orElse(null));
        List<CoolingLog> logs = new ArrayList<>(coolingLogs.findByStorageUnitIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                unit.getId(), start, now, Limit.of(MOST_LOGS)));
        logs.removeIf(log -> log.getSource() != device.getSourceType());     // never compare with sample data
        Collections.reverse(logs);

        List<Alert> recent = alerts.findByStorageUnitIdInAndOpenedAtBetweenOrderByOpenedAtAsc(
                List.of(unit.getId()), latest(now.minus(Duration.ofHours(24)), start), now);
        return MaintenanceRules.judge(MaintenanceRules.cycles(logs),
                count(recent, Alert.Type.HIGH_TEMPERATURE) + count(recent, Alert.Type.LOW_TEMPERATURE),
                count(recent, Alert.Type.COOLING_FAILURE));
    }

    private static int count(List<Alert> alerts, Alert.Type type) {
        return (int) alerts.stream().filter(a -> a.getAlertType() == type).count();
    }

    private static Instant latest(Instant... times) {
        return Arrays.stream(times).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElseThrow();
    }
}
