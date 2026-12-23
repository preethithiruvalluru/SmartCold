package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GpsLocationRepository extends JpaRepository<GpsLocation, Long> {

    boolean existsBySensorIdAndMessageId(Long sensorId, String messageId);

    Optional<GpsLocation> findFirstByShipmentIdOrderByRecordedAtDesc(Long shipmentId);

    List<GpsLocation> findByShipmentIdOrderByRecordedAtDesc(Long shipmentId, Limit limit);
}
