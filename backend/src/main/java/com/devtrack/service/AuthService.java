package com.devtrack.service;

import com.devtrack.dto.request.LoginRequest;
import com.devtrack.dto.request.RegisterRequest;
import com.devtrack.dto.response.AuthResponse;
import com.devtrack.entity.User;
import com.devtrack.enums.GlobalRole;
import com.devtrack.exception.DuplicateResourceException;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.mapper.UserMapper;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.JwtService;
import com.devtrack.security.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Handles user registration, authentication, and server-side JWT logout invalidation.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        // Always assign USER on self-registration to prevent privilege escalation.
        User user = new User(request.name().trim(), normalizedEmail, passwordHash, GlobalRole.USER);
        User saved = userRepository.save(user);

        UserPrincipal principal = UserPrincipal.from(saved);
        String token = jwtService.generateToken(principal);
        return AuthResponse.bearer(token, jwtService.getExpirationSeconds(), UserMapper.toResponse(saved));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String token = jwtService.generateToken(principal);
        return AuthResponse.bearer(token, jwtService.getExpirationSeconds(), UserMapper.toResponse(user));
    }

    @Transactional
    public void logout(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        // Incrementing tokenVersion immediately invalidates all previously issued JWTs for this user.
        user.incrementTokenVersion();
        userRepository.save(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
