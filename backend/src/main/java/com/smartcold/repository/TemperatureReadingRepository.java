package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TemperatureReadingRepository extends JpaRepository<TemperatureReading, Long> {

    boolean existsBySensorIdAndMessageId(Long sensorId, String messageId);

    Optional<TemperatureReading> findFirstByStorageUnitIdOrderByRecordedAtDesc(Long unitId);

    Optional<TemperatureReading> findFirstByStorageUnitIdAndRecordedAtBeforeOrderByRecordedAtDesc(Long unitId, Instant time);

    Optional<TemperatureReading> findFirstByStorageUnitIdAndRecordedAtAfterOrderByRecordedAtAsc(Long unitId, Instant time);

    Optional<TemperatureReading> findFirstByStorageUnitIdOrderByRecordedAtAsc(Long unitId);

    boolean existsByStorageUnitIdAndRecordedAtAfter(Long unitId, Instant time);

    List<TemperatureReading> findByStorageUnitIdAndRecordedAtBetweenOrderByRecordedAtDesc(
            Long unitId, Instant from, Instant to, Limit limit);

    List<TemperatureReading> findByShipmentIdAndRecordedAtBetweenOrderByRecordedAtDesc(
            Long shipmentId, Instant from, Instant to, Limit limit);

    List<TemperatureReading> findByStorageUnitIdInAndRecordedAtBetweenOrderByRecordedAtAsc(
            Collection<Long> unitIds, Instant from, Instant to);

    /** Last moment the door was closed. */
    @Query("""
            select max(r.recordedAt) from TemperatureReading r
            where r.storageUnitId = :unitId and r.recordedAt <= :time and r.doorOpen = false
            """)
    Instant lastDoorClosed(@Param("unitId") Long unitId, @Param("time") Instant time);

    /** Last moment cooling was off, or the temperature was within the limit. */
    @Query("""
            select max(r.recordedAt) from TemperatureReading r
            where r.storageUnitId = :unitId and r.recordedAt <= :time
              and (r.coolingOn = false or r.temperatureC <= :max)
            """)
    Instant lastTimeNotStrugglingToCool(@Param("unitId") Long unitId, @Param("time") Instant time,
                                        @Param("max") BigDecimal max);

    long countByStorageUnitIdAndRecordedAtBetween(Long id, Instant from, Instant to);

    /** For long periods: only the lowest and highest reading of each time slice, so no peak is lost. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM temperature_readings WHERE id IN (
              SELECT id FROM (
                SELECT id,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY temperature_c, id) AS low_rank,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY temperature_c DESC, id) AS high_rank
                FROM (SELECT id, temperature_c, TIMESTAMPDIFF(SECOND, :from, recorded_at) DIV :seconds AS slice
                      FROM temperature_readings
                      WHERE storage_unit_id = :id AND recorded_at BETWEEN :from AND :to) AS sliced
              ) AS ranked
              WHERE low_rank = 1 OR high_rank = 1)
            ORDER BY recorded_at
            """)
    List<TemperatureReading> thinForUnit(@Param("id") Long id, @Param("from") Instant from, @Param("to") Instant to,
            @Param("seconds") long seconds);

    long countByShipmentIdAndRecordedAtBetween(Long id, Instant from, Instant to);

    /** For long periods: only the lowest and highest reading of each time slice, so no peak is lost. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM temperature_readings WHERE id IN (
              SELECT id FROM (
                SELECT id,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY temperature_c, id) AS low_rank,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY temperature_c DESC, id) AS high_rank
                FROM (SELECT id, temperature_c, TIMESTAMPDIFF(SECOND, :from, recorded_at) DIV :seconds AS slice
                      FROM temperature_readings
                      WHERE shipment_id = :id AND recorded_at BETWEEN :from AND :to) AS sliced
              ) AS ranked
              WHERE low_rank = 1 OR high_rank = 1)
            ORDER BY recorded_at
            """)
    List<TemperatureReading> thinForShipment(@Param("id") Long id, @Param("from") Instant from, @Param("to") Instant to,
            @Param("seconds") long seconds);

    /** The history of a shipment as one average per time slice, for the prediction model. */
    @Query(nativeQuery = true, value = """
            SELECT TIMESTAMPDIFF(SECOND, :from, recorded_at) DIV :seconds * :seconds AS startSecond,
                   ROUND(AVG(temperature_c), 2) AS average
            FROM temperature_readings
            WHERE shipment_id = :id AND recorded_at >= :from
            GROUP BY startSecond ORDER BY startSecond
            """)
    List<SliceAverage> averages(@Param("id") Long shipmentId, @Param("from") Instant from,
                                @Param("seconds") long seconds);

    @Query("""
            select count(r) as readings, min(r.temperatureC) as lowest, max(r.temperatureC) as highest,
                   avg(r.temperatureC) as average,
                   coalesce(sum(case when r.temperatureC < :min or r.temperatureC > :max then 1 else 0 end), 0) as outside
            from TemperatureReading r
            where r.storageUnitId = :id and r.recordedAt between :from and :to
            """)
    UnitStatistics statistics(@Param("id") Long unitId, @Param("from") Instant from, @Param("to") Instant to,
                              @Param("min") BigDecimal min, @Param("max") BigDecimal max);

    Optional<TemperatureReading> findFirstByStorageUnitIdAndRecordedAtBetweenAndTemperatureCOrderByRecordedAtDesc(
            Long unitId, Instant from, Instant to, BigDecimal temperature);
}
