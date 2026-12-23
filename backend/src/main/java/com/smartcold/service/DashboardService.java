package com.smartcold.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

import com.smartcold.dto.AlertDtos.AlertResponse;
import com.smartcold.dto.DashboardDtos.Dashboard;
import com.smartcold.dto.UnitDtos.Level;
import com.smartcold.dto.UnitDtos.UnitStatus;
import com.smartcold.entity.Alert;
import com.smartcold.entity.Shipment;
import com.smartcold.entity.SpoilagePrediction;
import com.smartcold.repository.SpoilagePredictionRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything the dashboard page needs in one request, limited to what the user may see. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private final StorageUnitService units;
    private final AlertService alertService;
    private final SpoilagePredictionRepository predictions;
    private final AccessService access;

    public Dashboard load() {
        List<UnitStatus> statuses = units.list();
        List<Shipment> shipments = access.shipments();
        List<AlertResponse> open = alertService.list(Alert.Status.OPEN, null, 500);

        Map<String, Integer> risk = new LinkedHashMap<>();
        for (SpoilagePrediction.RiskLevel level : SpoilagePrediction.RiskLevel.values()) {
            risk.put(level.name(), 0);
        }
        boolean demoRisk = false;
        for (Shipment shipment : shipments) {
            if (!shipment.getStatus().isActive()) {
                continue;
            }
            var latest = predictions.findFirstByShipmentIdOrderByPredictedAtDesc(shipment.getId()).orElse(null);
            if (latest != null) {
                risk.merge(latest.getRiskLevel().name(), 1, Integer::sum);
                demoRisk |= latest.isDemo();
            }
        }

        return new Dashboard(
                Instant.now(),
                shipments.size(),
                (int) shipments.stream().filter(s -> s.getStatus().isActive()).count(),
                statuses.size(),
                count(statuses, Level.NORMAL),
                count(statuses, Level.WARNING),
                count(statuses, Level.CRITICAL),
                count(statuses, Level.NO_DATA),
                (int) statuses.stream().filter(s -> Boolean.TRUE.equals(s.coolingOn())).count(),
                (int) statuses.stream().filter(s -> s.deviceUid() != null).count(),
                (int) statuses.stream().filter(s -> "ONLINE".equals(s.connectivity())).count(),
                average(statuses.stream().map(UnitStatus::temperatureC).toList()),
                average(statuses.stream().map(UnitStatus::humidityPct).toList()),
                open.size(),
                (int) open.stream().filter(a -> a.severity() == Alert.Severity.CRITICAL).count(),
                (int) open.stream().filter(a -> a.type() == Alert.Type.SHIPMENT_VIOLATION
                        || a.type() == Alert.Type.HIGH_TEMPERATURE
                        || a.type() == Alert.Type.LOW_TEMPERATURE).count(),
                risk,
                demoRisk,
                statuses,
                alertService.list(null, null, 5));
    }

    private static int count(List<UnitStatus> statuses, Level level) {
        return (int) statuses.stream().filter(s -> s.level() == level).count();
    }

    private static BigDecimal average(List<BigDecimal> values) {
        List<BigDecimal> present = values.stream().filter(Objects::nonNull).toList();
        if (present.isEmpty()) {
            return null;
        }
        return present.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(present.size()), 1, RoundingMode.HALF_UP);
    }
}
