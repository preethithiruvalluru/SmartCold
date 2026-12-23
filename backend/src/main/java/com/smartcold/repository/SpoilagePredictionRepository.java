package com.smartcold.repository;

import java.util.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.*;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpoilagePredictionRepository extends JpaRepository<SpoilagePrediction, Long> {

    List<SpoilagePrediction> findByShipmentIdOrderByPredictedAtDesc(Long shipmentId, Limit limit);

    Optional<SpoilagePrediction> findFirstByShipmentIdOrderByPredictedAtDesc(Long shipmentId);
}
