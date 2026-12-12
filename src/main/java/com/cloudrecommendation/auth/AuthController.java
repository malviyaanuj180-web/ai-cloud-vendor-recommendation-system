package com.cloudrecommendation.auth;

import com.cloudrecommendation.auth.dto.AuthResponse;
import com.cloudrecommendation.auth.dto.LoginRequest;
import com.cloudrecommendation.auth.dto.RegisterRequest;
import com.cloudrecommendation.entity.User;
import com.cloudrecommendation.repository.UserRepository;
import com.cloudrecommendation.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Account registration, JWT login, profile lookup and account deletion")
public class AuthController {

    public record MeResponse(Long id, String name, String email, LocalDateTime createdAt) {
    }

    public record DeleteAccountRequest(
            @NotBlank(message = "Password is required")
            String password
    ) {
    }

    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    @PostMapping("/register")
    @Operation(summary = "Create a new account and return a JWT")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with email and password and return a JWT")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Return the currently authenticated user's profile")
    @SecurityRequirement(name = "bearerAuth")
    public MeResponse me(@AuthenticationPrincipal UserDetails principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(principal.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return new MeResponse(user.getId(), user.getName(), user.getEmail(), user.getCreatedAt());
    }

    @DeleteMapping("/me")
    @Operation(summary = "Permanently delete the authenticated user's account and recommendation history")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<Void> deleteMe(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody DeleteAccountRequest request
    ) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authService.deleteAccount(principal.getUsername(), request.password());
        return ResponseEntity.noContent().build();
    }
}
