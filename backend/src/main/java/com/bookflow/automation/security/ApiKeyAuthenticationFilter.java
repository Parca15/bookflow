package com.bookflow.automation.security;

import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Autentica las llamadas de n8n con la cabecera {@code X-Api-Key}. La key identifica
 * a una sola empresa, así que n8n nunca puede leer ni escribir datos de otra.
 *
 * No es un @Component a propósito: así Spring Boot no lo registra como filtro
 * global y solo corre dentro de la cadena de seguridad de /api/v1/integrations/**.
 */
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Api-Key";

    private final CompanyIntegrationRepository integrationRepository;

    public ApiKeyAuthenticationFilter(CompanyIntegrationRepository integrationRepository) {
        this.integrationRepository = integrationRepository;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String apiKey = request.getHeader(HEADER);

        if (apiKey != null && apiKey.startsWith(ApiKeys.PREFIX)) {
            Optional<CompanyIntegration> integration =
                integrationRepository.findByApiKeyHash(ApiKeys.hash(apiKey))
                    .filter(CompanyIntegration::isEnabled);

            integration.ifPresent(ci -> {
                var authentication = new UsernamePasswordAuthenticationToken(
                    new IntegrationPrincipal(ci.getCompany().getId()),
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_INTEGRATION"))
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }

        filterChain.doFilter(request, response);
    }
}
