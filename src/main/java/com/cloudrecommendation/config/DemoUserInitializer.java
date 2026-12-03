package com.cloudrecommendation.config;

import com.cloudrecommendation.entity.User;
import com.cloudrecommendation.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds a demo account in development (or when {@code DEMO_USER_ENABLED=true}) so reviewers
 * can sign in immediately without registering first.
 */
@Component
public class DemoUserInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserInitializer.class);

    private final boolean enabled;
    private final String email;
    private final String password;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public DemoUserInitializer(
            @Value("${app.demo-user.enabled:false}") boolean enabled,
            @Value("${app.demo-user.email:demo@cloudwise.dev}") String email,
            @Value("${app.demo-user.password:demo12345}") String password,
            UserRepository users,
            PasswordEncoder encoder) {
        this.enabled = enabled;
        this.email = email;
        this.password = password;
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        String normalised = email.trim().toLowerCase();
        if (users.existsByEmail(normalised)) {
            return;
        }
        User demo = new User();
        demo.setName("Demo Architect");
        demo.setEmail(normalised);
        demo.setPassword(encoder.encode(password));
        users.save(demo);
        log.info("Seeded demo user {}", normalised);
    }
}
