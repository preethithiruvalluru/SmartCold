package com.smartcold.controller;

import com.smartcold.dto.AuthDtos.*;
import com.smartcold.dto.UserDtos.UserResponse;
import com.smartcold.exception.ApiException;
import com.smartcold.security.LoginLimiter;
import com.smartcold.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService auth;
    private final LoginLimiter limiter;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        auth.register(request);
        return new MessageResponse("Registered. An Admin must approve your account before you can log in.");
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String address = http.getRemoteAddr();
        limiter.check(address, request.email());
        try {
            LoginResponse response = auth.login(request);
            limiter.success(address, request.email());
            return response;
        } catch (ApiException e) {
            if (e.getStatus() == HttpStatus.UNAUTHORIZED) {
                limiter.wrongPassword(address, request.email());
            }
            throw e;
        }
    }

    @GetMapping("/me")
    public UserResponse me() {
        return auth.me();
    }

    @PutMapping("/password")
    public MessageResponse changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        auth.changePassword(request);
        return new MessageResponse("Password changed");
    }
}
