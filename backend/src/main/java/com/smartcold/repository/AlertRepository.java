package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    @EntityGraph(attributePaths = {"storageUnit", "shipment"})
    @Query("""
            select a from Alert a
            where a.storageUnit.id in :unitIds
              and (:status is null or a.status = :status)
              and (:severity is null or a.severity = :severity)
            order by a.openedAt desc, a.id desc
            """)
    List<Alert> search(@Param("unitIds") Collection<Long> unitIds, @Param("status") Alert.Status status,
                       @Param("severity") Alert.Severity severity, Limit limit);

    List<Alert> findByStatusAndAlertTypeAndStorageUnitId(Alert.Status status, Alert.Type type, Long unitId);

    /** Open alerts nobody was told about yet. */
    @EntityGraph(attributePaths = {"storageUnit", "shipment"})
    List<Alert> findByStatusAndEmailSentAtIsNullAndIdGreaterThanAndSeverityInOrderById(
            Alert.Status status, Long id, Collection<Alert.Severity> severities);

    boolean existsByAlertTypeAndStorageUnitIdAndEmailSentAtAfter(Alert.Type type, Long unitId, Instant time);

    @Query("select coalesce(max(a.id), 0) from Alert a where a.openedAt < ?1")
    long lastIdBefore(Instant time);

    @Modifying
    @Transactional
    @Query("update Alert a set a.emailSentAt = :time where a.id in :ids")
    void markEmailed(@Param("ids") Collection<Long> ids, @Param("time") Instant time);

    Optional<Alert> findFirstByAlertTypeAndStorageUnitIdAndResolvedByUserIdNotNullOrderByResolvedAtDesc(
            Alert.Type type, Long unitId);

    List<Alert> findByStatusAndShipmentId(Alert.Status status, Long shipmentId);

    @EntityGraph(attributePaths = {"storageUnit", "shipment"})
    List<Alert> findByStorageUnitIdInAndOpenedAtBetweenOrderByOpenedAtAsc(
            Collection<Long> unitIds, Instant from, Instant to);
}
