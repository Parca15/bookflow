package com.bookflow.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    // Por IP y ruta. En un salón todo el equipo suele salir a internet con la misma
    // IP (el Wi-Fi del local), y una sola persona navegando rápido ya hace varias
    // llamadas a la misma ruta por minuto. Con 30 se veían errores 429 en uso normal.
    private static final int MAX_REQUESTS_PER_MINUTE = 120;
    private static final int LOGIN_MAX_REQUESTS = 5;
    private static final long WINDOW_MS = 60_000;
    // Por encima de este tamaño se borran los contadores vencidos, para que el
    // mapa no crezca sin límite (una entrada por IP y ruta).
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final ConcurrentHashMap<String, RequestCounter> requestCounts = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String clientIp = getClientIp(request);
        String path = request.getRequestURI();
        int limit = path.contains("/auth/login") ? LOGIN_MAX_REQUESTS : MAX_REQUESTS_PER_MINUTE;

        long now = System.currentTimeMillis();
        if (requestCounts.size() > CLEANUP_THRESHOLD) {
            requestCounts.values().removeIf(c -> c.isExpired(now));
        }

        RequestCounter counter = requestCounts.computeIfAbsent(
            clientIp + ":" + path,
            k -> new RequestCounter()
        );

        if (!counter.tryAcquire(limit)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                "{\"error\":\"Demasiadas solicitudes. Intenta de nuevo en un minuto.\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    /** Cabecera con la IP del usuario que pone el Worker de Cloudflare (frontend/worker/index.js). */
    static final String PROXY_CLIENT_IP_HEADER = "X-Bookflow-Client-IP";
    static final String PROXY_SECRET_HEADER = "X-Bookflow-Proxy-Secret";
    /**
     * IP con la que Cloudflare marca las peticiones que un Worker hace a otra zona
     * (CF-Connecting-IP). Es la misma para todos los Workers de todas las cuentas.
     */
    static final String CLOUDFLARE_WORKER_IP = "2a06:98c0:3600::103";

    @Value("${auth.proxy-secret:}")
    private String proxySecret = "";

    String getClientIp(HttpServletRequest request) {
        String cfIp = request.getHeader("CF-Connecting-IP");
        String proxiedIp = request.getHeader(PROXY_CLIENT_IP_HEADER);
        if (proxiedIp != null && !proxiedIp.isBlank() && isFromOurProxy(request, cfIp)) {
            return proxiedIp.trim();
        }
        return getDirectClientIp(request);
    }

    /**
     * El frontend llama a la API a través del Worker de Cloudflare, así que a Render
     * todas las peticiones le llegan con la misma IP de Workers. El Worker manda la
     * IP real del usuario en X-Bookflow-Client-IP.
     *
     * Con PROXY_SHARED_SECRET definido (en Render y como secreto del Worker) solo se
     * cree esa cabecera si trae el secreto. Sin él se acepta de cualquier petición que
     * venga de un Worker: alguien con su propio Worker podría falsearla, pero el límite
     * por cuenta de LoginAttemptService sigue aplicando.
     */
    private boolean isFromOurProxy(HttpServletRequest request, String cfIp) {
        if (proxySecret != null && !proxySecret.isBlank()) {
            String sent = request.getHeader(PROXY_SECRET_HEADER);
            return sent != null && MessageDigest.isEqual(
                sent.getBytes(StandardCharsets.UTF_8),
                proxySecret.getBytes(StandardCharsets.UTF_8)
            );
        }
        return CLOUDFLARE_WORKER_IP.equalsIgnoreCase(cfIp == null ? "" : cfIp.trim());
    }

    /**
     * IP real del cliente cuando llama directo a Render. Render está detrás de
     * Cloudflare, que siempre reescribe CF-Connecting-IP con la IP que se conectó.
     * El primer valor de X-Forwarded-For, en cambio, lo puede poner el propio
     * cliente. Sin Cloudflare (local, docker) se usa la última IP que añadió el proxy.
     */
    static String getDirectClientIp(HttpServletRequest request) {
        String cfIp = request.getHeader("CF-Connecting-IP");
        if (cfIp != null && !cfIp.isBlank()) {
            return cfIp.trim();
        }
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            String[] parts = xForwardedFor.split(",");
            return parts[parts.length - 1].trim();
        }
        return request.getRemoteAddr();
    }

    void setProxySecret(String proxySecret) {
        this.proxySecret = proxySecret;
    }

    private static class RequestCounter {
        private volatile long windowStart = System.currentTimeMillis();
        private final AtomicInteger count = new AtomicInteger(0);

        boolean isExpired(long now) {
            return now - windowStart > WINDOW_MS;
        }

        boolean tryAcquire(int maxRequests) {
            long now = System.currentTimeMillis();
            if (now - windowStart > WINDOW_MS) {
                synchronized (this) {
                    if (now - windowStart > WINDOW_MS) {
                        windowStart = now;
                        count.set(0);
                    }
                }
            }
            return count.incrementAndGet() <= maxRequests;
        }
    }
}
