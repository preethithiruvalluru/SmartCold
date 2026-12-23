package com.smartcold.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SensorRepository extends JpaRepository<Sensor, Long> {

    List<Sensor> findByDeviceIdOrderById(Long deviceId);
}
