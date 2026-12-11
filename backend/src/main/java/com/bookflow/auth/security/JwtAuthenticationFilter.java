package com.bookflow.auth.security;

import com.bookflow.auth.service.UserDetailsServiceImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter
    extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserDetailsServiceImpl userDetailsService;
    private final RevokedTokens revokedTokens;

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String jwt = getJwtFromRequest(request);

        if (StringUtils.hasText(jwt) &&
            jwtTokenProvider.validateToken(jwt) &&
            !revokedTokens.isRevoked(jwt)) {

            String email =
                jwtTokenProvider.getEmailFromToken(jwt);

            UserDetails userDetails;
            try {
                userDetails = userDetailsService.loadUserByUsername(email);
            } catch (UsernameNotFoundException e) {
                // Usuario borrado después de emitir el token: se trata como no autenticado.
                filterChain.doFilter(request, response);
                return;
            }

            // Un usuario desactivado pierde el acceso al momento, aunque su token
            // siga sin vencer.
            if (!userDetails.isEnabled()) {
                filterChain.doFilter(request, response);
                return;
            }

            UsernamePasswordAuthenticationToken
                authentication =
                new UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.getAuthorities()
                );

            authentication.setDetails(
                new WebAuthenticationDetailsSource()
                    .buildDetails(request)
            );

            SecurityContextHolder.getContext()
                .setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    /** Cabecera que el frontend pone en todas sus llamadas (ver frontend/src/services/api.js). */
    public static final String CSRF_HEADER = "X-Requested-With";

    private String getJwtFromRequest(
        HttpServletRequest request
    ) {

        String bearerToken =
            request.getHeader("Authorization");

        if (StringUtils.hasText(bearerToken) &&
            bearerToken.startsWith("Bearer ")) {

            return bearerToken.substring(7);
        }

        String cookieToken = SessionCookie.read(request);
        if (StringUtils.hasText(cookieToken) && passesCsrfCheck(request)) {
            return cookieToken;
        }

        return null;
    }

    /**
     * Segunda defensa contra CSRF además de SameSite=Strict: si la sesión viene en
     * la cookie, las peticiones que cambian datos deben traer una cabecera propia.
     * Un formulario o un <img> de otro sitio no pueden ponerla, y un fetch de otro
     * origen con esa cabecera necesita un preflight CORS que no se le concede.
     */
    static boolean passesCsrfCheck(HttpServletRequest request) {
        String method = request.getMethod();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
            return true;
        }
        return StringUtils.hasText(request.getHeader(CSRF_HEADER));
    }
}
