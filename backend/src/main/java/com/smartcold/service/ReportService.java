package com.smartcold.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.*;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds the reports from the stored data, limited to the units and shipments the user may see. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private static final int MAX_DAYS = 92;

    private final StorageUnitRepository units;
    private final TemperatureReadingRepository temperatures;
    private final HumidityReadingRepository humidities;
    private final CoolingLogRepository coolingLogs;
    private final AlertRepository alerts;
    private final SpoilagePredictionRepository predictions;
    private final AccessService access;

    @Value("${smartcold.report.zone:Asia/Kolkata}")
    private String zoneName;

    public Report build(String type, LocalDate from, LocalDate to, Long shipmentId) {
        LocalDate today = LocalDate.now(zone());
        return switch (type) {
            case "daily" -> {
                LocalDate day = from != null ? from : today;
                yield temperature("daily", "Daily temperature report", day, day);
            }
            case "weekly" -> {
                LocalDate end = to != null ? to : today;
                yield temperature("weekly", "Weekly temperature report", end.minusDays(6), end);
            }
            case "violations" -> violations(range(from, to, today));
            case "cooling" -> cooling(range(from, to, today));
            case "humidity" -> humidity(range(from, to, today));
            case "shipment" -> shipment(shipmentId);
            case "ai-risk" -> aiRisk();
            default -> throw ApiException.notFound(
                    "Unknown report. Use daily, weekly, shipment, violations, cooling, humidity or ai-risk.");
        };
    }

    private record Range(LocalDate first, LocalDate last) {
    }

    private Range range(LocalDate from, LocalDate to, LocalDate today) {
        LocalDate last = to != null ? to : today;
        LocalDate first = from != null ? from : last.minusDays(6);
        if (first.isAfter(last) || first.plusDays(MAX_DAYS).isBefore(last)) {
            throw ApiException.badRequest("Choose a period of 1 to " + MAX_DAYS + " days");
        }
        return new Range(first, last);
    }

    private Report temperature(String type, String title, LocalDate first, LocalDate last) {
        Map<Long, StorageUnit> visible = visibleUnits();
        List<TemperatureReading> readings = visible.isEmpty() ? List.of()
                : temperatures.findByStorageUnitIdInAndRecordedAtBetweenOrderByRecordedAtAsc(
                        visible.keySet(), start(first), end(last));
        Map<String, List<TemperatureReading>> groups = new TreeMap<>();
        readings.forEach(r -> groups.computeIfAbsent(
                day(r.getRecordedAt()) + "|" + visible.get(r.getStorageUnitId()).getCode(),
                key -> new ArrayList<>()).add(r));

        List<List<Object>> rows = new ArrayList<>();
        groups.forEach((key, list) -> {
            String[] parts = key.split("\\|");
            StorageUnit unit = visible.get(list.get(0).getStorageUnitId());
            List<BigDecimal> values = list.stream().map(TemperatureReading::getTemperatureC).toList();
            long outOfRange = values.stream()
                    .filter(v -> UnitStatusService.outside(v, unit.getMinTempC(), unit.getMaxTempC())).count();
            rows.add(row(parts[0], parts[1], list.size(), Collections.min(values), Collections.max(values),
                    average(values), outOfRange, sources(list.stream().map(TemperatureReading::getSource).toList())));
        });
        return new Report(type, title, period(first, last),
                List.of("Date", "Unit", "Readings", "Min °C", "Max °C", "Average °C", "Out of range", "Data source"),
                rows, sourceNotes(readings.stream().map(TemperatureReading::getSource).toList()));
    }

    private Report humidity(Range range) {
        Map<Long, StorageUnit> visible = visibleUnits();
        List<HumidityReading> readings = visible.isEmpty() ? List.of()
                : humidities.findByStorageUnitIdInAndRecordedAtBetweenOrderByRecordedAtAsc(
                        visible.keySet(), start(range.first()), end(range.last()));
        Map<String, List<HumidityReading>> groups = new TreeMap<>();
        readings.forEach(r -> groups.computeIfAbsent(
                day(r.getRecordedAt()) + "|" + visible.get(r.getStorageUnitId()).getCode(),
                key -> new ArrayList<>()).add(r));

        List<List<Object>> rows = new ArrayList<>();
        groups.forEach((key, list) -> {
            String[] parts = key.split("\\|");
            StorageUnit unit = visible.get(list.get(0).getStorageUnitId());
            List<BigDecimal> values = list.stream().map(HumidityReading::getHumidityPct).toList();
            boolean checked = unit.getMinHumidityPct() != null || unit.getMaxHumidityPct() != null;
            Object outOfRange = checked ? values.stream().filter(v -> UnitStatusService.outside(
                    v, unit.getMinHumidityPct(), unit.getMaxHumidityPct())).count() : "not checked";
            rows.add(row(parts[0], parts[1], list.size(), Collections.min(values), Collections.max(values),
                    average(values), outOfRange, sources(list.stream().map(HumidityReading::getSource).toList())));
        });
        return new Report("humidity", "Humidity report", period(range.first(), range.last()),
                List.of("Date", "Unit", "Readings", "Min %", "Max %", "Average %", "Out of range", "Data source"),
                rows, sourceNotes(readings.stream().map(HumidityReading::getSource).toList()));
    }

    private Report violations(Range range) {
        Map<Long, StorageUnit> visible = visibleUnits();
        List<List<Object>> rows = new ArrayList<>();
        if (!visible.isEmpty()) {
            alerts.findByStorageUnitIdInAndOpenedAtBetweenOrderByOpenedAtAsc(
                            visible.keySet(), start(range.first()), end(range.last())).stream()
                    .filter(a -> a.getAlertType() == Alert.Type.HIGH_TEMPERATURE
                            || a.getAlertType() == Alert.Type.LOW_TEMPERATURE
                            || a.getAlertType() == Alert.Type.SHIPMENT_VIOLATION)
                    .forEach(a -> rows.add(row(time(a.getOpenedAt()), a.getStorageUnit().getCode(),
                            a.getShipment() == null ? "-" : a.getShipment().getShipmentCode(),
                            a.getAlertType().name(), a.getTriggerValue(), a.getLimitValue(),
                            a.getStatus().name(), a.getResolvedAt() == null ? "-" : time(a.getResolvedAt()))));
        }
        return new Report("violations", "Temperature violation report", period(range.first(), range.last()),
                List.of("Started", "Unit", "Shipment", "Type", "Worst °C", "Limit °C", "Status", "Resolved"),
                rows, List.of());
    }

    private Report cooling(Range range) {
        Map<Long, StorageUnit> visible = visibleUnits();
        List<CoolingLog> logs = visible.isEmpty() ? List.of()
                : coolingLogs.findByStorageUnitIdInAndOccurredAtBetweenOrderByOccurredAtAsc(
                        visible.keySet(), start(range.first()), end(range.last()));
        List<List<Object>> rows = new ArrayList<>();
        Map<Long, Instant> switchedOn = new HashMap<>();
        Map<String, Long> onSeconds = new TreeMap<>();
        for (CoolingLog log : logs) {
            String code = visible.get(log.getStorageUnitId()).getCode();
            rows.add(row(time(log.getOccurredAt()), code, log.getAction().name(), log.getControlMode().name(),
                    log.getReason(), log.getTemperatureC(), log.getSource().name()));
            if (log.getAction() == CoolingLog.Action.ON) {
                switchedOn.putIfAbsent(log.getStorageUnitId(), log.getOccurredAt());
            } else {
                Instant on = switchedOn.remove(log.getStorageUnitId());
                if (on != null) {
                    onSeconds.merge(code, Duration.between(on, log.getOccurredAt()).getSeconds(), Long::sum);
                }
            }
        }
        List<String> notes = new ArrayList<>();
        onSeconds.forEach((code, seconds) ->
                notes.add(code + ": cooling ran for about " + seconds / 60 + " minutes (completed ON-OFF cycles)."));
        notes.addAll(sourceNotes(logs.stream().map(CoolingLog::getSource).toList()));
        return new Report("cooling", "Cooling system report", period(range.first(), range.last()),
                List.of("Time", "Unit", "Action", "Mode", "Reason", "Temperature °C", "Data source"), rows, notes);
    }

    private Report shipment(Long shipmentId) {
        if (shipmentId == null) {
            throw ApiException.badRequest("Add ?shipmentId= to choose the shipment");
        }
        Shipment s = access.requireShipment(shipmentId);
        Product product = s.getProduct();
        List<TemperatureReading> readings = temperatures.findByShipmentIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                s.getId(), Instant.EPOCH, Instant.now().plusSeconds(3600), org.springframework.data.domain.Limit.of(100000));
        List<BigDecimal> values = readings.stream().map(TemperatureReading::getTemperatureC).toList();
        long outOfRange = values.stream()
                .filter(v -> UnitStatusService.outside(v, product.getMinTempC(), product.getMaxTempC())).count();

        List<List<Object>> rows = new ArrayList<>();
        rows.add(row("Shipment", s.getShipmentCode()));
        rows.add(row("Product", product.getName()));
        rows.add(row("Storage unit", s.getStorageUnit().getCode()));
        rows.add(row("Status", s.getStatus().name()));
        rows.add(row("Route", Objects.toString(s.getOrigin(), "-") + " to " + Objects.toString(s.getDestination(), "-")));
        rows.add(row("Started", s.getStartedAt() == null ? "-" : time(s.getStartedAt())));
        rows.add(row("Ended", s.getEndedAt() == null ? "-" : time(s.getEndedAt())));
        rows.add(row("Allowed temperature", LimitRules.celsius(product.getMinTempC()) + " to "
                + LimitRules.celsius(product.getMaxTempC())));
        rows.add(row("Limit source", product.getLimitSource()));
        rows.add(row("Readings", readings.size()));
        rows.add(row("Lowest °C", values.isEmpty() ? "-" : Collections.min(values)));
        rows.add(row("Highest °C", values.isEmpty() ? "-" : Collections.max(values)));
        rows.add(row("Average °C", values.isEmpty() ? "-" : average(values)));
        rows.add(row("Readings out of range", outOfRange));
        predictions.findFirstByShipmentIdOrderByPredictedAtDesc(s.getId()).ifPresent(p -> rows.add(
                row("Latest spoilage risk" + (p.isDemo() ? " (demo)" : ""),
                        p.getRiskLevel() + " (" + p.getRiskScore() + ") - " + p.getExplanation())));

        List<String> notes = new ArrayList<>(sourceNotes(readings.stream().map(TemperatureReading::getSource).toList()));
        notes.add("Readings cover only the times the device recorded data. This report does not prove the goods are safe.");
        return new Report("shipment", "Shipment report " + s.getShipmentCode(), "Whole shipment",
                List.of("Item", "Value"), rows, notes);
    }

    private Report aiRisk() {
        List<List<Object>> rows = new ArrayList<>();
        access.shipments().stream().sorted(Comparator.comparing(Shipment::getId)).forEach(s ->
                predictions.findFirstByShipmentIdOrderByPredictedAtDesc(s.getId()).ifPresent(p -> rows.add(row(
                        s.getShipmentCode(), s.getProduct().getName(), s.getStatus().name(), p.getRiskLevel().name(),
                        p.getRiskScore(), time(p.getPredictedAt()), p.isDemo() ? "yes" : "no", p.getExplanation()))));
        return new Report("ai-risk", "AI spoilage risk report", "Latest prediction of each shipment",
                List.of("Shipment", "Product", "Status", "Risk", "Score", "Predicted", "Demo", "Explanation"), rows,
                List.of("Risk values are estimates. A low risk does not prove that a product is safe."));
    }

    private Map<Long, StorageUnit> visibleUnits() {
        Map<Long, StorageUnit> map = new HashMap<>();
        units.findAllById(access.unitIds()).forEach(u -> map.put(u.getId(), u));
        return map;
    }

    private ZoneId zone() {
        return ZoneId.of(zoneName);
    }

    private Instant start(LocalDate date) {
        return date.atStartOfDay(zone()).toInstant();
    }

    private Instant end(LocalDate date) {
        return date.plusDays(1).atStartOfDay(zone()).toInstant().minusMillis(1);
    }

    private String day(Instant instant) {
        return LocalDate.ofInstant(instant, zone()).toString();
    }

    private String time(Instant instant) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone()).format(instant);
    }

    private String period(LocalDate first, LocalDate last) {
        return (first.equals(last) ? first.toString() : first + " to " + last) + " (" + zoneName + " time)";
    }

    private static List<Object> row(Object... cells) {
        return Arrays.asList(cells);
    }

    private static BigDecimal average(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    private static String sources(List<ReadingSource> list) {
        return String.join(", ", new TreeSet<>(list.stream().map(Enum::name).toList()));
    }

    /** Makes sure test data is never mistaken for real measurements. */
    private static List<String> sourceNotes(List<ReadingSource> list) {
        if (list.stream().anyMatch(s -> s != ReadingSource.HARDWARE)) {
            return List.of("Contains SAMPLE or SIMULATED data, not only real hardware measurements.");
        }
        return List.of();
    }
}
