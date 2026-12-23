package com.smartcold.service;

import java.util.Comparator;
import java.util.List;

import com.smartcold.dto.UserDtos.*;
import com.smartcold.entity.User;
import com.smartcold.entity.UserAssignment;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.ShipmentRepository;
import com.smartcold.repository.StorageUnitRepository;
import com.smartcold.repository.UserAssignmentRepository;
import com.smartcold.repository.UserRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** User management (Admin only). */
@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository users;
    private final UserAssignmentRepository assignments;
    private final StorageUnitRepository units;
    private final ShipmentRepository shipments;
    private final AuthService authService;
    private final AccessService access;

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAll().stream().sorted(Comparator.comparing(User::getId)).map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserDetail get(Long id) {
        User user = find(id);
        List<UserAssignment> mine = assignments.findByUserId(id);
        return new UserDetail(UserResponse.from(user),
                mine.stream().map(UserAssignment::getStorageUnitId).filter(x -> x != null).sorted().toList(),
                mine.stream().map(UserAssignment::getShipmentId).filter(x -> x != null).sorted().toList());
    }

    /** Used to approve a new account (give it a role and make it ACTIVE) or to disable one. */
    public UserDetail update(Long id, UpdateUserRequest request) {
        User user = find(id);
        if (request.status() == User.Status.ACTIVE && request.role() == null) {
            throw ApiException.badRequest("An active user needs a role");
        }
        if (id.equals(access.currentUserId())
                && (request.status() != User.Status.ACTIVE || request.role() != User.Role.ADMIN)) {
            throw ApiException.badRequest("You cannot remove your own Admin access");
        }
        user.setFullName(request.fullName().trim());
        user.setRole(request.role());
        user.setStatus(request.status());
        return get(id);
    }

    /** Replaces everything the user was assigned to. */
    public UserDetail assign(Long id, AssignmentsRequest request) {
        find(id);
        List<Long> unitIds = request.storageUnitIds().stream().distinct().toList();
        List<Long> shipmentIds = request.shipmentIds().stream().distinct().toList();
        if (units.findAllById(unitIds).size() != unitIds.size()) {
            throw ApiException.badRequest("One of the storage units does not exist");
        }
        if (shipments.findAllById(shipmentIds).size() != shipmentIds.size()) {
            throw ApiException.badRequest("One of the shipments does not exist");
        }
        assignments.deleteAllForUser(id);
        unitIds.forEach(unitId -> save(id, unitId, null));
        shipmentIds.forEach(shipmentId -> save(id, null, shipmentId));
        return get(id);
    }

    public void resetPassword(Long id, ResetPasswordRequest request) {
        find(id).setPasswordHash(authService.hash(request.newPassword()));
    }

    private void save(Long userId, Long unitId, Long shipmentId) {
        UserAssignment assignment = new UserAssignment();
        assignment.setUserId(userId);
        assignment.setStorageUnitId(unitId);
        assignment.setShipmentId(shipmentId);
        assignments.save(assignment);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
    }
}
