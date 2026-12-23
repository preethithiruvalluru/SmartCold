package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HumidityReadingRepository extends JpaRepository<HumidityReading, Long> {

    boolean existsBySensorIdAndMessageId(Long sensorId, String messageId);

    Optional<HumidityReading> findFirstByStorageUnitIdOrderByRecordedAtDesc(Long unitId);

    List<HumidityReading> findByStorageUnitIdAndRecordedAtBetweenOrderByRecordedAtDesc(
            Long unitId, Instant from, Instant to, Limit limit);

    List<HumidityReading> findByStorageUnitIdInAndRecordedAtBetweenOrderByRecordedAtAsc(
            Collection<Long> unitIds, Instant from, Instant to);

    long countByStorageUnitIdAndRecordedAtBetween(Long id, Instant from, Instant to);

    /** For long periods: only the lowest and highest reading of each time slice, so no peak is lost. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM humidity_readings WHERE id IN (
              SELECT id FROM (
                SELECT id,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY humidity_pct, id) AS low_rank,
                  ROW_NUMBER() OVER (PARTITION BY slice ORDER BY humidity_pct DESC, id) AS high_rank
                FROM (SELECT id, humidity_pct, TIMESTAMPDIFF(SECOND, :from, recorded_at) DIV :seconds AS slice
                      FROM humidity_readings
                      WHERE storage_unit_id = :id AND recorded_at BETWEEN :from AND :to) AS sliced
              ) AS ranked
              WHERE low_rank = 1 OR high_rank = 1)
            ORDER BY recorded_at
            """)
    List<HumidityReading> thinForUnit(@Param("id") Long id, @Param("from") Instant from, @Param("to") Instant to,
            @Param("seconds") long seconds);

    /** The history of a shipment as one average per time slice, for the prediction model. */
    @Query(nativeQuery = true, value = """
            SELECT TIMESTAMPDIFF(SECOND, :from, recorded_at) DIV :seconds * :seconds AS startSecond,
                   ROUND(AVG(humidity_pct), 2) AS average
            FROM humidity_readings
            WHERE shipment_id = :id AND recorded_at >= :from
            GROUP BY startSecond ORDER BY startSecond
            """)
    List<SliceAverage> averages(@Param("id") Long shipmentId, @Param("from") Instant from,
                                @Param("seconds") long seconds);
}
