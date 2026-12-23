package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoolingLogRepository extends JpaRepository<CoolingLog, Long> {

    boolean existsByDeviceIdAndMessageId(Long deviceId, String messageId);

    List<CoolingLog> findByStorageUnitIdAndOccurredAtBetweenOrderByOccurredAtDesc(
            Long unitId, Instant from, Instant to, Limit limit);

    List<CoolingLog> findByStorageUnitIdInAndOccurredAtBetweenOrderByOccurredAtAsc(
            Collection<Long> unitIds, Instant from, Instant to);
}
