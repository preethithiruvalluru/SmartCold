package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @Override
    @EntityGraph(attributePaths = {"product", "storageUnit"})
    List<Shipment> findAll();

    @EntityGraph(attributePaths = {"product", "storageUnit"})
    List<Shipment> findByStorageUnitIdIn(Collection<Long> unitIds);

    @EntityGraph(attributePaths = {"product", "storageUnit"})
    List<Shipment> findByStatusIn(Collection<Shipment.Status> statuses);

    Optional<Shipment> findFirstByStorageUnitIdAndStatusIn(Long unitId, Collection<Shipment.Status> statuses);

    @EntityGraph(attributePaths = {"product", "storageUnit"})
    Optional<Shipment> findWithDetailsById(Long id);

    boolean existsByShipmentCodeIgnoreCase(String shipmentCode);

    /** The shipment that was inside a unit at a given moment. */
    @Query("""
            select s from Shipment s
            where s.storageUnit.id = :unitId
              and s.status in (com.smartcold.entity.Shipment.Status.IN_TRANSIT,
                               com.smartcold.entity.Shipment.Status.IN_STORAGE,
                               com.smartcold.entity.Shipment.Status.DELIVERED)
              and s.startedAt <= :time
              and (s.endedAt is null or s.endedAt >= :time)
            order by s.startedAt desc
            """)
    List<Shipment> findInUnitAt(@Param("unitId") Long unitId, @Param("time") Instant time, Limit limit);
}
