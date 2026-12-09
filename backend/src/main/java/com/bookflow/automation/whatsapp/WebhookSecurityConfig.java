package com.bookflow.automation.whatsapp;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cadena propia para el webhook de Evolution: sin JWT ni sesión. La protección es el
 * token secreto de la URL, que valida {@link EvolutionWebhookController}.
 */
@Configuration
public class WebhookSecurityConfig {

    public static final String BASE = "/api/v1/webhooks/whatsapp";

    @Bean
    @Order(2)
    public SecurityFilterChain whatsappWebhookSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher(BASE + "/**")
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.disable())
            .anonymous(anonymous -> anonymous.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
