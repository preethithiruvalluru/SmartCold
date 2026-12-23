package com.smartcold.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

import com.smartcold.dto.ReadingDtos.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.*;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * History for graphs and maps. Default period: the last 24 hours. Points are returned oldest first.
 * With {@code points} set, long periods are thinned to about that many real readings.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReadingService {

    private static final int MAX_POINTS = 5000;

    private final TemperatureReadingRepository temperatures;
    private final HumidityReadingRepository humidities;
    private final GpsLocationRepository gpsLocations;
    private final CoolingLogRepository coolingLogs;
    private final AccessService access;

    private record Period(Instant from, Instant to, Limit limit) {
        /** Length of one time slice when a graph asks for about {@code points} readings (two per slice). */
        long sliceSeconds(int points) {
            return Math.max(1, Duration.between(from, to).getSeconds() * 2 / points + 1);
        }

        static Period of(Instant from, Instant to, int limit) {
            Instant end = to == null ? Instant.now() : to;
            Instant start = from == null ? end.minus(Duration.ofHours(24)) : from;
            if (start.isAfter(end)) {
                throw ApiException.badRequest("'from' must be before 'to'");
            }
            return new Period(start, end, Limit.of(Math.max(1, Math.min(limit, MAX_POINTS))));
        }
    }

    public List<TemperaturePoint> unitTemperatures(Long unitId, Instant from, Instant to, int limit, Integer points) {
        access.requireUnit(unitId);
        Period p = Period.of(from, to, limit);
        if (points != null && temperatures.countByStorageUnitIdAndRecordedAtBetween(unitId, p.from(), p.to())
                > checkPoints(points)) {
            return temperatures.thinForUnit(unitId, p.from(), p.to(), p.sliceSeconds(points))
                    .stream().map(TemperaturePoint::from).toList();
        }
        return oldestFirst(temperatures.findByStorageUnitIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                unitId, p.from(), p.to(), p.limit()).stream().map(TemperaturePoint::from).toList());
    }

    public List<HumidityPoint> unitHumidity(Long unitId, Instant from, Instant to, int limit, Integer points) {
        access.requireUnit(unitId);
        Period p = Period.of(from, to, limit);
        if (points != null && humidities.countByStorageUnitIdAndRecordedAtBetween(unitId, p.from(), p.to())
                > checkPoints(points)) {
            return humidities.thinForUnit(unitId, p.from(), p.to(), p.sliceSeconds(points))
                    .stream().map(HumidityPoint::from).toList();
        }
        return oldestFirst(humidities.findByStorageUnitIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                unitId, p.from(), p.to(), p.limit()).stream().map(HumidityPoint::from).toList());
    }

    public List<CoolingEvent> coolingEvents(Long unitId, Instant from, Instant to, int limit) {
        access.requireUnit(unitId);
        Period p = Period.of(from, to, limit);
        return oldestFirst(coolingLogs.findByStorageUnitIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                unitId, p.from(), p.to(), p.limit()).stream().map(CoolingEvent::from).toList());
    }

    public List<TemperaturePoint> shipmentTemperatures(Long shipmentId, Instant from, Instant to, int limit,
                                                       Integer points) {
        access.requireShipment(shipmentId);
        Period p = Period.of(from, to, limit);
        if (points != null && temperatures.countByShipmentIdAndRecordedAtBetween(shipmentId, p.from(), p.to())
                > checkPoints(points)) {
            return temperatures.thinForShipment(shipmentId, p.from(), p.to(), p.sliceSeconds(points))
                    .stream().map(TemperaturePoint::from).toList();
        }
        return oldestFirst(temperatures.findByShipmentIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                shipmentId, p.from(), p.to(), p.limit()).stream().map(TemperaturePoint::from).toList());
    }

    public List<GpsPoint> shipmentRoute(Long shipmentId, int limit) {
        access.requireShipment(shipmentId);
        return oldestFirst(gpsLocations.findByShipmentIdOrderByRecordedAtDesc(shipmentId,
                Limit.of(Math.max(1, Math.min(limit, MAX_POINTS)))).stream().map(GpsPoint::from).toList());
    }

    private static int checkPoints(int points) {
        if (points < 50 || points > 2000) {
            throw ApiException.badRequest("points must be between 50 and 2000");
        }
        return points;
    }

    private static <T> List<T> oldestFirst(List<T> newestFirst) {
        List<T> copy = new java.util.ArrayList<>(newestFirst);
        Collections.reverse(copy);
        return copy;
    }
}
