package com.bookflow.common.config;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.UserDetailsServiceImpl;
import com.bookflow.auth.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class TenantFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;

    private static final Pattern COMPANY_ID_PATTERN =
        Pattern.compile("/api/v1/companies/(\\d+)");

    // Gestión de la empresa en sí (ver, editar, desactivar, activar, borrar). Esas rutas
    // ya exigen SUPER_ADMIN (o ADMIN de la propia empresa) con @PreAuthorize; el SUPER_ADMIN
    // pertenece a una empresa, pero administra todas, así que aquí no se le restringe.
    private static final Pattern COMPANY_ADMIN_PATTERN =
        Pattern.compile("^/api/v1/companies/\\d+(/permanent|/activate)?/?$");

    private static final Pattern APPOINTMENT_COMPANY_PATTERN =
        Pattern.compile("/api/v1/appointments/company/(\\d+)");

    // Prefijos que no pasan por el control de empresa. OJO: no incluir aquí
    // "/api/v1/companies": como se compara con startsWith, dejaría sin control
    // todas las rutas /api/v1/companies/{id}/... (clientes, pagos, reportes...).
    // Las rutas sin companyId en la URL ya pasan solas (extractCompanyIdFromPath = null).
    private static final String[] TENANT_EXEMPT_PATHS = {
        "/api/v1/auth/login",
        // La API de n8n usa API key por empresa (ver automation.security), no usuarios.
        "/api/v1/integrations/",
        // Webhook de Evolution API: lo protege un token secreto en la URL.
        "/api/v1/webhooks/",
        "/v3/api-docs",
        "/swagger-ui"
    };

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();

        for (String exempt : TENANT_EXEMPT_PATHS) {
            if (path.startsWith(exempt)) {
                filterChain.doFilter(request, response);
                return;
            }
        }

        Authentication authentication =
            SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        String email = authentication.getName();

        // JwtAuthenticationFilter ya cargó al usuario en esta misma petición.
        Object loaded = request.getAttribute(UserDetailsServiceImpl.CURRENT_USER_ATTRIBUTE);
        User user = loaded instanceof User cached && email.equalsIgnoreCase(cached.getEmail())
            ? cached
            : userRepository.findByEmailWithRole(email).orElse(null);

        if (user == null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write(
                "{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Usuario no encontrado\"}"
            );
            return;
        }

        Long userCompanyId = user.getCompany().getId();

        if (userCompanyId == null) {
            filterChain.doFilter(request, response);
            return;
        }

        if (isSuperAdmin(user) && COMPANY_ADMIN_PATTERN.matcher(path).matches()) {
            filterChain.doFilter(request, response);
            return;
        }

        Long requestCompanyId = extractCompanyIdFromPath(path);

        if (requestCompanyId != null && !requestCompanyId.equals(userCompanyId)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                "{\"status\":403,\"error\":\"Forbidden\",\"message\":\"No tienes acceso a los recursos de esta empresa\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static boolean isSuperAdmin(User user) {
        return user.getRole() != null
            && user.getRole().getLevel() != null
            && user.getRole().getLevel() >= 100;
    }

    private Long extractCompanyIdFromPath(String path) {
        Matcher matcher = COMPANY_ID_PATTERN.matcher(path);
        if (matcher.find()) {
            return Long.parseLong(matcher.group(1));
        }

        matcher = APPOINTMENT_COMPANY_PATTERN.matcher(path);
        if (matcher.find()) {
            return Long.parseLong(matcher.group(1));
        }

        return null;
    }
}
