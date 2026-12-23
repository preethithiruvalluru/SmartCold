package com.smartcold.dto;

import java.time.Instant;
import java.util.List;

import com.smartcold.entity.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** User data. The password hash is never included. */
public final class UserDtos {

    private UserDtos() {
    }

    public record UserResponse(Long id, String fullName, String email, User.Role role, User.Status status,
                               Instant createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getStatus(),
                    u.getCreatedAt());
        }
    }

    public record UserDetail(UserResponse user, List<Long> storageUnitIds, List<Long> shipmentIds) {
    }

    public record UpdateUserRequest(
            @NotBlank @Size(max = 100) String fullName,
            User.Role role,
            @NotNull User.Status status) {
    }

    public record AssignmentsRequest(@NotNull List<Long> storageUnitIds, @NotNull List<Long> shipmentIds) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String newPassword) {
    }
}
