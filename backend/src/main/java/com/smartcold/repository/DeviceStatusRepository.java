package com.smartcold.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceStatusRepository extends JpaRepository<DeviceStatus, Long> {

    Optional<DeviceStatus> findByDeviceId(Long deviceId);

    List<DeviceStatus> findByConnectivityAndLastSeenAtBefore(DeviceStatus.Connectivity connectivity, Instant time);
}
