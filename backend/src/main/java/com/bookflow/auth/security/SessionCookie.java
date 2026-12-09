package com.bookflow.auth.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Cookie de sesión con el JWT.
 *
 * - HttpOnly: el JavaScript de la página no la puede leer, así que un script
 *   inyectado (XSS) no puede robar el token como pasaba con localStorage.
 * - Secure: solo viaja por HTTPS (los navegadores la aceptan también en localhost).
 * - SameSite=Strict: el navegador no la envía en peticiones que vienen de otro
 *   sitio, que es la defensa principal contra CSRF. El frontend llama a la API
 *   desde su mismo origen (el Worker de Cloudflare hace de proxy de /api), así
 *   que no hace falta SameSite=None ni cookies de terceros (Safari las bloquea).
 * - Path=/api: no se envía al pedir la página ni los archivos estáticos.
 */
@Component
public class SessionCookie {

    public static final String NAME = "bf_session";
    private static final String PATH = "/api";

    private final long maxAgeMs;
    private final boolean secure;

    public SessionCookie(
        @Value("${jwt.expiration}") long maxAgeMs,
        @Value("${auth.cookie.secure:true}") boolean secure
    ) {
        this.maxAgeMs = maxAgeMs;
        this.secure = secure;
    }

    public String create(String token) {
        return base(token).maxAge(Duration.ofMillis(maxAgeMs)).build().toString();
    }

    public String clear() {
        return base("").maxAge(0).build().toString();
    }

    public static String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
            .httpOnly(true)
            .secure(secure)
            .sameSite("Strict")
            .path(PATH);
    }
}
