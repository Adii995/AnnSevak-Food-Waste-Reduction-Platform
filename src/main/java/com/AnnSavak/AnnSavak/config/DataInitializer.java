
package com.AnnSavak.AnnSavak.config;

import com.AnnSavak.AnnSavak.entity.User;
import com.AnnSavak.AnnSavak.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner createAdmin(
            UserRepository users,
            PasswordEncoder encoder) {

        return args -> {

            // Read new admin credentials from environment variables.
            String email = System.getenv("ADMIN_EMAIL");
            String password = System.getenv("ADMIN_INITIAL_PASSWORD");

            // Do not create an admin if credentials are missing.
            if (email == null || email.isBlank()
                    || password == null || password.length() < 14
                    || password.getBytes(
                    java.nio.charset.StandardCharsets.UTF_8
            ).length > 72) {
                return;
            }

            String normalizedEmail = email.trim().toLowerCase();

            User existingAdmin = users.findByEmail(normalizedEmail)
                    .orElse(null);

            // Never convert an existing normal user into an admin.
            if (existingAdmin != null
                    && !"ADMIN".equals(existingAdmin.getRole())) {
                throw new IllegalStateException(
                        "ADMIN_EMAIL already belongs to a non-admin user."
                );
            }

            // Create the admin only once.
            // Do not reset the password on every application restart.
            if (existingAdmin == null) {

                User admin = new User();

                admin.setName("AnnSavak Admin");
                admin.setEmail(normalizedEmail);
                admin.setPassword(encoder.encode(password));
                admin.setRole("ADMIN");
                admin.setAccountType("ADMIN");
                admin.setCategory("ADMIN");
                admin.setStatus("APPROVED");
                admin.setAccountStatus("ACTIVE");

                users.save(admin);
            }
        };
    }
}
