package com.smartcold.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.smartcold.dto.AlertDtos.AlertResponse;
import com.smartcold.entity.Alert;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.AlertRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AlertService {

    private final AlertRepository alerts;
    private final AccessService access;

    @Transactional(readOnly = true)
    public List<AlertResponse> list(Alert.Status status, Alert.Severity severity, int limit) {
        Set<Long> unitIds = access.unitIds();
        if (unitIds.isEmpty()) {
            return List.of();
        }
        return alerts.search(unitIds, status, severity, Limit.of(Math.max(1, Math.min(limit, 500))))
                .stream().map(AlertResponse::from).toList();
    }

    /** A person confirms the problem has been dealt with. */
    public AlertResponse resolve(Long id) {
        Alert alert = alerts.findById(id).orElseThrow(() -> ApiException.notFound("Alert not found"));
        access.requireUnit(alert.getStorageUnit().getId());
        if (alert.getStatus() == Alert.Status.RESOLVED) {
            throw ApiException.conflict("This alert is already resolved");
        }
        alert.setStatus(Alert.Status.RESOLVED);
        alert.setResolvedAt(Instant.now());
        alert.setResolvedByUserId(access.currentUserId());
        return AlertResponse.from(alert);
    }
}
