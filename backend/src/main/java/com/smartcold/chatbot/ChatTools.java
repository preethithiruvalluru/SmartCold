package com.smartcold.chatbot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.smartcold.dto.AlertDtos.AlertResponse;
import com.smartcold.dto.ReadingDtos.*;
import com.smartcold.dto.ShipmentDtos.ShipmentLocation;
import com.smartcold.dto.ShipmentDtos.ShipmentResponse;
import com.smartcold.dto.UnitDtos.UnitStatus;
import com.smartcold.entity.Alert;
import com.smartcold.entity.CoolingLog;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.TemperatureReadingRepository;
import com.smartcold.repository.UnitStatistics;
import com.smartcold.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Everything Claude can look up. Each tool only READS, and it uses the same services as the website, so the
 * logged-in user sees nothing more here than on the pages. There is no tool that changes anything.
 */
@Component
@RequiredArgsConstructor
class ChatTools {

    /** {@code parameters}: JSON schema of each parameter. */
    record Tool(String name, String description, Map<String, Object> parameters, List<String> required,
                Function<Input, Object> action) {
    }

    private static final int MOST_ALERTS = 40;
    private static final Set<Alert.Type> TEMPERATURE_ALERTS =
            EnumSet.of(Alert.Type.HIGH_TEMPERATURE, Alert.Type.LOW_TEMPERATURE, Alert.Type.SHIPMENT_VIOLATION);

    private final StorageUnitService units;
    private final ShipmentService shipments;
    private final AlertService alerts;
    private final ReadingService readings;
    private final ProductService products;
    private final MaintenanceService maintenance;
    private final TemperatureReadingRepository temperatures;
    private final JsonMapper json;

    @Value("${smartcold.report.zone}")
    private ZoneId zone;

    List<Tool> all() {
        return List.of(
                new Tool("get_storage_units",
                        "Current state of all storage units of this user: temperature, humidity, allowed range, "
                                + "cooling, door, mains power, sensor, connection, and the shipment inside. "
                                + "Use it for every question about the present.",
                        Map.of(), List.of(), in -> units.list().stream().map(this::unit).toList()),
                new Tool("get_shipments",
                        "Shipments of this user with product, status, unit, last position, open temperature "
                                + "violations and the latest spoilage risk (0 to 100).",
                        Map.of("status", choice("Which shipments. Default: ACTIVE.", "ACTIVE", "PLANNED",
                                "FINISHED", "ALL")),
                        List.of(), this::shipments),
                new Tool("get_alerts",
                        "Alerts with type, severity, time, description, worst value and recommended action. "
                                + "Newest first, at most " + MOST_ALERTS + ".",
                        Map.of("status", choice("Default: OPEN.", "OPEN", "RESOLVED", "ALL"),
                                "hours", number("Only alerts that began in the last hours", 1, 720),
                                "code", text("Only for this storage unit code or shipment code")),
                        List.of(), this::alerts),
                new Tool("get_unit_history",
                        "What happened in one storage unit: lowest, highest and average temperature, time outside the "
                                + "range, temperature curve, humidity, cooling switches, door openings. Use it to "
                                + "explain why a temperature changed.",
                        Map.of("unit_code", text("For example CR-VAC-01"),
                                "hours", number("How far back. Default: 6", 1, 168)),
                        List.of("unit_code"), this::unitHistory),
                new Tool("get_spoilage_risk",
                        "Latest result of the machine learning model for one shipment, with the explanation, the "
                                + "numbers the model used and the earlier scores.",
                        Map.of("shipment_code", text("For example SHP-1002")),
                        List.of("shipment_code"), this::spoilageRisk),
                new Tool("get_summary",
                        "Report for a period: per unit the lowest, highest and average temperature, the share of "
                                + "readings outside the range and the cooling activity; number of temperature "
                                + "violations and other alerts; active shipments with their risk.",
                        Map.of("period", choice("TODAY starts at midnight.", "TODAY", "LAST_7_DAYS")),
                        List.of("period"), this::summary),
                new Tool("get_product_limits",
                        "Configured storage limits of all products, with the source of each limit.",
                        Map.of(), List.of(), in -> products.list().stream().filter(p -> p.active()).map(p -> row(
                                "product", p.name(), "category", p.category(), "minTempC", p.minTempC(),
                                "maxTempC", p.maxTempC(), "targetTempC", p.targetTempC(),
                                "minHumidityPct", p.minHumidityPct(), "maxHumidityPct", p.maxHumidityPct(),
                                "sourceOfLimit", p.limitSource())).toList()),
                new Tool("get_equipment_health",
                        "Maintenance check of the cooling units: whether one cools more slowly, runs longer or starts "
                                + "more often than usual. LEARNING means there are not enough cooling cycles yet.",
                        Map.of(), List.of(), in -> maintenance.list()));
    }

    /** The current situation for the Emergency mode. */
    Object situation() {
        return row("units", units.list().stream().map(this::unit).toList(),
                "openAlerts", alerts.list(Alert.Status.OPEN, null, MOST_ALERTS).stream().map(this::alert).toList());
    }

    String time(Instant time) {
        return time == null ? null
                : DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(zone).format(time);
    }

    // ---------------------------------------------------------------- the tools

    private Map<String, Object> unit(UnitStatus s) {
        return row("code", s.unit().code(), "name", s.unit().name(), "location", s.unit().locationText(),
                "level", s.level(), "problems", s.reasons(),
                "temperatureC", s.temperatureC() == null ? "no value" : s.temperatureC(),
                "allowedMinC", s.unit().minTempC(), "allowedMaxC", s.unit().maxTempC(),
                "coolingStartsAtC", s.unit().coolOnTempC(), "coolingStopsAtC", s.unit().coolOffTempC(),
                "humidityPct", s.humidityPct(), "allowedMinHumidityPct", s.unit().minHumidityPct(),
                "allowedMaxHumidityPct", s.unit().maxHumidityPct(),
                "cooling", onOff(s.coolingOn()), "controlMode", s.unit().controlMode(),
                "door", s.doorOpen() == null ? null : s.doorOpen() ? "OPEN" : "CLOSED",
                "mainsPower", onOff(s.mainsPower()), "temperatureSensor",
                s.sensorOk() == null ? null : s.sensorOk() ? "OK" : "FAILED",
                "device", s.deviceUid(), "connection", s.connectivity(), "lastSeen", time(s.lastSeenAt()),
                "lastReading", time(s.lastReadingAt()), "dataSource", s.readingSource(),
                "shipmentInside", s.activeShipmentCode());
    }

    private Object shipments(Input in) {
        String status = in.text("status", "ACTIVE").toUpperCase(Locale.ROOT);
        Map<Long, ShipmentLocation> places = shipments.locations().stream()
                .collect(Collectors.toMap(ShipmentLocation::shipmentId, Function.identity()));
        List<Map<String, Object>> found = shipments.list(null).stream()
                .filter(s -> switch (status) {
                    case "PLANNED" -> s.status().name().equals("PLANNED");
                    case "FINISHED" -> s.status().isFinished();
                    case "ALL" -> true;
                    default -> s.status().isActive();
                })
                .map(s -> shipment(s, places.get(s.id()))).toList();
        return row("status", status, "count", found.size(), "shipments", found);
    }

    private Map<String, Object> shipment(ShipmentResponse s, ShipmentLocation place) {
        Map<String, Object> row = row("code", s.shipmentCode(), "product", s.productName(), "status", s.status(),
                "storageUnit", s.storageUnitCode(), "origin", s.origin(), "destination", s.destination(),
                "started", time(s.startedAt()), "ended", time(s.endedAt()),
                "openTemperatureViolation", place == null ? null : place.temperatureViolation());
        if (place != null && place.latitude() != null) {
            row.put("lastPosition", row("latitude", place.latitude(), "longitude", place.longitude(),
                    "time", time(place.recordedAt()), "speedKmph", place.speedKmph(), "dataSource", place.source(),
                    "kmToDestinationStraightLine", distanceKm(place),
                    "hint", "The page GPS tracking shows it on a map."));
        }
        shipments.predictions(s.id()).stream().findFirst().ifPresent(p -> row.put("spoilageRisk", risk(p)));
        return row;
    }

    private Object alerts(Input in) {
        String status = in.text("status", "OPEN").toUpperCase(Locale.ROOT);
        Instant since = in.has("hours") ? Instant.now().minus(Duration.ofHours(in.number("hours", 24, 1, 720))) : null;
        String code = in.text("code", null);
        List<AlertResponse> found = alerts.list("ALL".equals(status) ? null
                        : "RESOLVED".equals(status) ? Alert.Status.RESOLVED : Alert.Status.OPEN, null, 500).stream()
                .filter(a -> since == null || a.openedAt().isAfter(since))
                .filter(a -> code == null || code.equalsIgnoreCase(a.storageUnitCode())
                        || code.equalsIgnoreCase(a.shipmentCode())).toList();
        return row("count", found.size(), "alerts", found.stream().limit(MOST_ALERTS).map(this::alert).toList());
    }

    private Map<String, Object> alert(AlertResponse a) {
        return row("type", a.type(), "severity", a.severity(), "status", a.status(), "unit", a.storageUnitCode(),
                "shipment", a.shipmentCode(), "began", time(a.openedAt()), "lastSeen", time(a.lastSeenAt()),
                "resolved", time(a.resolvedAt()), "description", a.description(), "worstValue", a.triggerValue(),
                "limit", a.limitValue(), "recommendedAction", a.recommendedAction());
    }

    private Object unitHistory(Input in) {
        UnitStatus unit = findUnit(in.text("unit_code", ""));
        int hours = in.number("hours", 6, 1, 168);
        Instant to = Instant.now();
        Instant from = to.minus(Duration.ofHours(hours));
        Long id = unit.unit().id();
        List<TemperaturePoint> curve = readings.unitTemperatures(id, from, to, 500, 60);
        List<HumidityPoint> humidity = readings.unitHumidity(id, from, to, 500, 60);
        List<CoolingEvent> cooling = readings.coolingEvents(id, from, to, 30);
        DateTimeFormatter shortTime = DateTimeFormatter.ofPattern(hours > 24 ? "d MMM HH:mm" : "HH:mm", Locale.ENGLISH)
                .withZone(zone);
        return row("now", unit(unit), "hours", hours, "temperature", statistics(unit, from, to),
                "curve", curve.stream().map(p -> shortTime.format(p.recordedAt()) + " " + p.temperatureC() + " C"
                        + (p.coolingOn() ? ", cooling on" : "") + (p.doorOpen() ? ", door open" : "")).toList(),
                "humidityPct", humidity.isEmpty() ? "no readings" : row(
                        "lowest", humidity.stream().map(HumidityPoint::humidityPct).min(BigDecimal::compareTo).get(),
                        "highest", humidity.stream().map(HumidityPoint::humidityPct).max(BigDecimal::compareTo).get()),
                "coolingSwitches", cooling.stream().map(c -> shortTime.format(c.occurredAt()) + " " + c.action()
                        + " (" + c.controlMode() + ", " + c.reason() + ") at " + c.temperatureC() + " C").toList(),
                "alertsInThisTime", alerts.list(null, null, 200).stream()
                        .filter(a -> a.storageUnitId().equals(id) && a.openedAt().isAfter(from))
                        .limit(15).map(this::alert).toList());
    }

    private Object spoilageRisk(Input in) {
        ShipmentResponse shipment = findShipment(in.text("shipment_code", ""));
        List<PredictionResponse> list = shipments.predictions(shipment.id());
        if (list.isEmpty()) {
            return row("shipment", shipment.shipmentCode(), "result", "There is no prediction for this shipment yet.");
        }
        PredictionResponse latest = list.getFirst();
        return row("shipment", shipment.shipmentCode(), "product", shipment.productName(), "latest", risk(latest),
                "detailsUsedByTheModel", latest.details() == null ? null : json.readTree(latest.details()),
                "earlier", list.stream().skip(1).limit(10)
                        .map(p -> time(p.predictedAt()) + ": " + p.riskLevel() + ", " + percent(p.riskScore())).toList());
    }

    private Object summary(Input in) {
        boolean week = "LAST_7_DAYS".equalsIgnoreCase(in.text("period", "TODAY"));
        Instant to = Instant.now();
        Instant from = week ? to.minus(Duration.ofDays(7)) : LocalDate.now(zone).atStartOfDay(zone).toInstant();
        List<AlertResponse> began = alerts.list(null, null, 500).stream()
                .filter(a -> a.openedAt().isAfter(from)).toList();
        List<Map<String, Object>> perUnit = units.list().stream().map(u -> {
            Map<String, Object> row = statistics(u, from, to);
            List<CoolingEvent> events = readings.coolingEvents(u.unit().id(), from, to, 5000);
            row.put("coolingStarts", events.stream().filter(e -> e.action() == CoolingLog.Action.ON).count());
            row.put("coolingMinutes", coolingMinutes(events));
            return row;
        }).toList();
        return row("from", time(from), "to", time(to), "units", perUnit,
                "temperatureViolations", began.stream().filter(a -> TEMPERATURE_ALERTS.contains(a.type())
                        && a.type() != Alert.Type.SHIPMENT_VIOLATION).count(),
                "alertsByType", began.stream().collect(Collectors.groupingBy(a -> a.type().name(), TreeMap::new,
                        Collectors.counting())),
                "openAlertsNow", alerts.list(Alert.Status.OPEN, null, 500).size(),
                "activeShipments", ((Map<?, ?>) shipments(new Input(Map.of()))).get("shipments"));
    }

    // ---------------------------------------------------------------- helpers

    private Map<String, Object> statistics(UnitStatus unit, Instant from, Instant to) {
        UnitStatistics s = temperatures.statistics(unit.unit().id(), from, to, unit.unit().minTempC(),
                unit.unit().maxTempC());
        Map<String, Object> row = row("unit", unit.unit().code(), "readings", s.getReadings());
        if (s.getReadings() > 0) {
            row.putAll(row("lowestC", s.getLowest(), "highestC", s.getHighest(),
                    "highestAt", temperatures.findFirstByStorageUnitIdAndRecordedAtBetweenAndTemperatureCOrderByRecordedAtDesc(
                            unit.unit().id(), from, to, s.getHighest()).map(r -> time(r.getRecordedAt())).orElse(null),
                    "averageC", BigDecimal.valueOf(s.getAverage()).setScale(2, RoundingMode.HALF_UP),
                    "readingsOutsideRange", s.getOutside(),
                    "percentOutsideRange", BigDecimal.valueOf(100.0 * s.getOutside() / s.getReadings())
                            .setScale(1, RoundingMode.HALF_UP)));
        }
        return row;
    }

    private static long coolingMinutes(List<CoolingEvent> events) {
        long seconds = 0;
        Instant on = null;
        for (CoolingEvent e : events) {
            if (e.action() == CoolingLog.Action.ON) {
                on = on == null ? e.occurredAt() : on;
            } else if (on != null) {
                seconds += Duration.between(on, e.occurredAt()).getSeconds();
                on = null;
            }
        }
        return seconds / 60;
    }

    private Map<String, Object> risk(PredictionResponse p) {
        return row("level", p.riskLevel(), "score", percent(p.riskScore()), "time", time(p.predictedAt()),
                "explanation", p.explanation(), "demonstrationResult", p.demo(), "note", p.disclaimer());
    }

    private UnitStatus findUnit(String code) {
        return units.list().stream().filter(u -> u.unit().code().equalsIgnoreCase(code.trim())).findFirst()
                .orElseThrow(() -> ApiException.notFound("No storage unit " + code + " is visible to this user. Known: "
                        + units.list().stream().map(u -> u.unit().code()).toList()));
    }

    private ShipmentResponse findShipment(String code) {
        return shipments.list(null).stream().filter(s -> s.shipmentCode().equalsIgnoreCase(code.trim())).findFirst()
                .orElseThrow(() -> ApiException.notFound("No shipment " + code + " is visible to this user. Known: "
                        + shipments.list(null).stream().map(ShipmentResponse::shipmentCode).toList()));
    }

    private static Long distanceKm(ShipmentLocation s) {
        if (s.destinationLat() == null || s.destinationLng() == null) {
            return null;
        }
        double lat1 = Math.toRadians(s.latitude().doubleValue());
        double lat2 = Math.toRadians(s.destinationLat().doubleValue());
        double dLat = lat2 - lat1;
        double dLng = Math.toRadians(s.destinationLng().subtract(s.longitude()).doubleValue());
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLng / 2), 2);
        return Math.round(2 * 6371 * Math.asin(Math.sqrt(a)));
    }

    private static String percent(BigDecimal score) {
        return score.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + " of 100";
    }

    private static String onOff(Boolean value) {
        return value == null ? null : value ? "ON" : "OFF";
    }

    /** A map in this order, without the empty values. */
    static Map<String, Object> row(Object... namesAndValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            if (namesAndValues[i + 1] != null) {
                row.put((String) namesAndValues[i], namesAndValues[i + 1]);
            }
        }
        return row;
    }

    private static Map<String, Object> text(String description) {
        return Map.of("type", "string", "description", description);
    }

    private static Map<String, Object> choice(String description, String... values) {
        return Map.of("type", "string", "enum", List.of(values), "description", description);
    }

    private static Map<String, Object> number(String description, int min, int max) {
        return Map.of("type", "integer", "description", description + " (" + min + " to " + max + ")");
    }

    /** What Claude filled in. Nothing is trusted: wrong types and too large numbers are corrected here. */
    record Input(Map<?, ?> values) {

        boolean has(String name) {
            return values.get(name) != null;
        }

        String text(String name, String otherwise) {
            Object value = values.get(name);
            return value == null || value.toString().isBlank() ? otherwise : value.toString().trim();
        }

        int number(String name, int otherwise, int min, int max) {
            return values.get(name) instanceof Number n ? Math.clamp(n.longValue(), min, max) : otherwise;
        }
    }
}
