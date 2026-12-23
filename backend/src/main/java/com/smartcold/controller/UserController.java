package com.smartcold.controller;

import java.util.List;

import com.smartcold.dto.AuthDtos.MessageResponse;
import com.smartcold.dto.UserDtos.*;
import com.smartcold.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class UserController {

    private final UserService users;

    @GetMapping
    public List<UserResponse> list() {
        return users.list();
    }

    @GetMapping("/{id}")
    public UserDetail get(@PathVariable Long id) {
        return users.get(id);
    }

    @PutMapping("/{id}")
    public UserDetail update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return users.update(id, request);
    }

    @PutMapping("/{id}/assignments")
    public UserDetail assign(@PathVariable Long id, @Valid @RequestBody AssignmentsRequest request) {
        return users.assign(id, request);
    }

    @PutMapping("/{id}/password")
    public MessageResponse resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        users.resetPassword(id, request);
        return new MessageResponse("Password reset");
    }
}
