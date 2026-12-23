package com.smartcold.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, Long> {

    @EntityGraph(attributePaths = "storageUnit")
    Optional<Device> findByDeviceUid(String deviceUid);

    @EntityGraph(attributePaths = "storageUnit")
    List<Device> findByStorageUnitIdInOrderById(Collection<Long> unitIds);

    @EntityGraph(attributePaths = "storageUnit")
    List<Device> findAllBy();

    @EntityGraph(attributePaths = "storageUnit")
    Optional<Device> findByStorageUnitId(Long storageUnitId);

    boolean existsByDeviceUidIgnoreCase(String deviceUid);
}
