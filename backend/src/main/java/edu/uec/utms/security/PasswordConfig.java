package edu.uec.utms.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password encoder lives in its own configuration class on purpose:
 * {@code SecurityConfig} depends on services (e.g. {@code UserService}) that
 * themselves need a {@link PasswordEncoder}; defining the bean there would make
 * bean creation circular.
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // {bcrypt} default id; upgrade path to {argon2} stays open via DelegatingPasswordEncoder
        return org.springframework.security.crypto.factory.PasswordEncoderFactories
                .createDelegatingPasswordEncoder();
    }
}
