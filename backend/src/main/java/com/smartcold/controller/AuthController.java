package com.smartcold.controller;

import com.smartcold.config.SmartColdProperties;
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
    private final SmartColdProperties properties;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        auth.register(request);
        return new MessageResponse("Registered. An Admin must approve your account before you can log in.");
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String address = addressOf(http);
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

    /** Behind a proxy, all visitors come from the address of the proxy. Then a header has the real one. */
    private String addressOf(HttpServletRequest http) {
        String header = properties.clientAddressHeader();
        String real = header == null || header.isBlank() ? null : http.getHeader(header);
        return real == null || real.isBlank() ? http.getRemoteAddr() : real.strip();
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
