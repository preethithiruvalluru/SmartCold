package com.smartcold.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.smartcold.dto.AuthDtos.ChangePasswordRequest;
import com.smartcold.dto.AuthDtos.LoginRequest;
import com.smartcold.dto.AuthDtos.LoginResponse;
import com.smartcold.dto.AuthDtos.RegisterRequest;
import com.smartcold.dto.UserDtos.UserResponse;
import com.smartcold.entity.User;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.UserRepository;
import com.smartcold.security.AccessService;
import com.smartcold.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registration, login and password change. */
@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AccessService access;

    /** New accounts are PENDING: they cannot log in until an Admin gives them a role. */
    public void register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(hash(request.password()));
        user.setStatus(User.Status.PENDING);
        users.save(user);
    }

    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        // One message for both cases, so nobody can find out which emails exist
        if (user == null || !matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Wrong email or password");
        }
        if (user.getStatus() == User.Status.PENDING) {
            throw ApiException.forbidden("Your account is waiting for an Admin to approve it");
        }
        if (user.getStatus() == User.Status.DISABLED) {
            throw ApiException.forbidden("Your account is disabled");
        }
        JwtService.Token token = jwtService.issue(user);
        return new LoginResponse(token.value(), token.expiresAt(), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public UserResponse me() {
        return UserResponse.from(access.currentUser());
    }

    public void changePassword(ChangePasswordRequest request) {
        User user = access.currentUser();
        if (!matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("The current password is wrong");
        }
        user.setPasswordHash(hash(request.newPassword()));
    }

    /** BCrypt can only use the first 72 bytes, so longer passwords are refused. */
    String hash(String password) {
        if (tooLong(password)) {
            throw ApiException.badRequest("The password is too long");
        }
        return passwordEncoder.encode(password);
    }

    private boolean matches(String password, String storedHash) {
        return storedHash.startsWith("$2") && !tooLong(password) && passwordEncoder.matches(password, storedHash);
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }
}
