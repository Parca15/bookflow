package com.bookflow.automation.security;

import com.bookflow.automation.repository.CompanyIntegrationRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;

/**
 * Cadena de seguridad separada para la API que consume n8n. Va antes que la
 * cadena principal (JWT) y solo aplica a /api/v1/integrations/**.
 */
@Configuration
public class IntegrationSecurityConfig {

    public static final String PATH = "/api/v1/integrations/**";

    @Bean
    @Order(1)
    public SecurityFilterChain integrationSecurityFilterChain(
        HttpSecurity http,
        CompanyIntegrationRepository integrationRepository
    ) throws Exception {

        http
            .securityMatcher(PATH)
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
                .anyRequest().hasRole("INTEGRATION")
            )
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, ex) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.getWriter().write(
                        "{\"status\":401,\"error\":\"Unauthorized\","
                            + "\"message\":\"API key inválida o integración desactivada\"}"
                    );
                })
            )
            .addFilterBefore(
                new ApiKeyAuthenticationFilter(integrationRepository),
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
