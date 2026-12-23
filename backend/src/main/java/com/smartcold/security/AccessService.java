package com.smartcold.security;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.smartcold.entity.Shipment;
import com.smartcold.entity.StorageUnit;
import com.smartcold.entity.User;
import com.smartcold.entity.UserAssignment;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.ShipmentRepository;
import com.smartcold.repository.StorageUnitRepository;
import com.smartcold.repository.UserAssignmentRepository;
import com.smartcold.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Decides which units and shipments the logged-in user may see. Admins see everything. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessService {

    private final UserRepository users;
    private final UserAssignmentRepository assignments;
    private final StorageUnitRepository units;
    private final ShipmentRepository shipments;

    public Long currentUserId() {
        return Long.valueOf(authentication().getName());
    }

    public User currentUser() {
        return users.findById(currentUserId()).orElseThrow(() -> ApiException.unauthorized("Please log in"));
    }

    public boolean isAdmin() {
        return authentication().getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** Units assigned to the user, plus units currently holding a shipment assigned to the user. */
    public Set<Long> unitIds() {
        if (isAdmin()) {
            return units.findAll().stream().map(StorageUnit::getId).collect(Collectors.toSet());
        }
        List<UserAssignment> mine = assignments.findByUserId(currentUserId());
        Set<Long> ids = new HashSet<>();
        mine.stream().filter(a -> a.getStorageUnitId() != null).forEach(a -> ids.add(a.getStorageUnitId()));
        List<Long> shipmentIds = mine.stream().map(UserAssignment::getShipmentId).filter(id -> id != null).toList();
        shipments.findAllById(shipmentIds).stream()
                .filter(s -> s.getStatus().isActive())
                .forEach(s -> ids.add(s.getStorageUnit().getId()));
        return ids;
    }

    /** Shipments assigned to the user, plus all shipments of the user's assigned units. */
    public List<Shipment> shipments() {
        if (isAdmin()) {
            return shipments.findAll();
        }
        List<UserAssignment> mine = assignments.findByUserId(currentUserId());
        Set<Long> assignedShipments = mine.stream().map(UserAssignment::getShipmentId)
                .filter(id -> id != null).collect(Collectors.toSet());
        Set<Long> assignedUnits = mine.stream().map(UserAssignment::getStorageUnitId)
                .filter(id -> id != null).collect(Collectors.toSet());
        return shipments.findAll().stream()
                .filter(s -> assignedShipments.contains(s.getId())
                        || assignedUnits.contains(s.getStorageUnit().getId()))
                .toList();
    }

    public StorageUnit requireUnit(Long unitId) {
        StorageUnit unit = units.findById(unitId)
                .orElseThrow(() -> ApiException.notFound("Storage unit not found"));
        if (!unitIds().contains(unitId)) {
            throw ApiException.forbidden("You are not assigned to this storage unit");
        }
        return unit;
    }

    public Shipment requireShipment(Long shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> ApiException.notFound("Shipment not found"));
        if (!isAdmin() && shipments().stream().noneMatch(s -> s.getId().equals(shipmentId))) {
            throw ApiException.forbidden("You are not assigned to this shipment");
        }
        return shipment;
    }

    private static Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
