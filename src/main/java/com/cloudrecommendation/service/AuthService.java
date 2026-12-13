
package com.cloudrecommendation.service;

import com.cloudrecommendation.auth.dto.AuthResponse;
import com.cloudrecommendation.auth.dto.LoginRequest;
import com.cloudrecommendation.auth.dto.RegisterRequest;
import com.cloudrecommendation.entity.User;
import com.cloudrecommendation.history.RecommendationRunRepository;
import com.cloudrecommendation.repository.UserRepository;
import com.cloudrecommendation.security.JwtService;
import com.cloudrecommendation.userdata.AiChatMessageRepository;
import com.cloudrecommendation.userdata.CostEstimateRecordRepository;
import com.cloudrecommendation.userdata.SavedRecommendationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RecommendationRunRepository recommendationRunRepository;
    private final SavedRecommendationRepository savedRecommendationRepository;
    private final AiChatMessageRepository aiChatMessageRepository;
    private final CostEstimateRecordRepository costEstimateRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            RecommendationRunRepository recommendationRunRepository,
            SavedRecommendationRepository savedRecommendationRepository,
            AiChatMessageRepository aiChatMessageRepository,
            CostEstimateRecordRepository costEstimateRecordRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            JwtService jwtService) {

        this.userRepository = userRepository;
        this.recommendationRunRepository = recommendationRunRepository;
        this.savedRecommendationRepository = savedRecommendationRepository;
        this.aiChatMessageRepository = aiChatMessageRepository;
        this.costEstimateRecordRepository = costEstimateRecordRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        String email = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "An account with this email already exists"
            );
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        User savedUser = userRepository.save(user);

        UserDetails userDetails =
                userDetailsService.loadUserByUsername(savedUser.getEmail());

        String token = jwtService.generateToken(userDetails);

        return new AuthResponse(
                token,
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getEmail()
        );
    }

    public AuthResponse login(LoginRequest request) {

        String email = request.getEmail().trim().toLowerCase();

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email,
                        request.getPassword()
                )
        );

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(
                        "User account not found"
                ));

        UserDetails userDetails =
                userDetailsService.loadUserByUsername(email);

        String token = jwtService.generateToken(userDetails);

        return new AuthResponse(
                token,
                user.getId(),
                user.getName(),
                user.getEmail()
        );
    }

    @Transactional
    public void deleteAccount(String email, String password) {
        String normalizedEmail = email.trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Incorrect password"
            );
        }

        recommendationRunRepository.deleteAllForUser(user.getId());
        savedRecommendationRepository.deleteAllForUser(user.getId());
        aiChatMessageRepository.deleteAllForUser(user.getId());
        costEstimateRecordRepository.deleteAllForUser(user.getId());
        userRepository.delete(user);
    }
}
