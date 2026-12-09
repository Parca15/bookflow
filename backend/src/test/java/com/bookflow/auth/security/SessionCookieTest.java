package com.bookflow.auth.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import jakarta.servlet.http.Cookie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionCookieTest {

    private final SessionCookie cookie = new SessionCookie(86_400_000L, true);

    @Test
    void session_cookie_is_httponly_secure_strict_and_scoped_to_api() {
        String header = cookie.create("abc.def.ghi");
        assertTrue(header.startsWith("bf_session=abc.def.ghi"));
        assertTrue(header.contains("HttpOnly"));
        assertTrue(header.contains("Secure"));
        assertTrue(header.contains("SameSite=Strict"));
        assertTrue(header.contains("Path=/api"));
        assertTrue(header.contains("Max-Age=86400"));
    }

    @Test
    void clear_expires_cookie() {
        assertTrue(cookie.clear().contains("Max-Age=0"));
    }

    @Test
    void reads_cookie_from_request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("otra", "x"), new Cookie(SessionCookie.NAME, "tok"));
        assertEquals("tok", SessionCookie.read(request));
    }

    @Test
    void unsafe_methods_need_csrf_header() {
        MockHttpServletRequest get = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        assertTrue(JwtAuthenticationFilter.passesCsrfCheck(get));

        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/api/v1/companies/1/clients");
        assertFalse(JwtAuthenticationFilter.passesCsrfCheck(post));

        post.addHeader(JwtAuthenticationFilter.CSRF_HEADER, "XMLHttpRequest");
        assertTrue(JwtAuthenticationFilter.passesCsrfCheck(post));
    }
}
