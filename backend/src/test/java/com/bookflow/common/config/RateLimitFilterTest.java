package com.bookflow.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateLimitFilterTest {

    @Test
    void prefers_cloudflare_ip_over_client_supplied_forwarded_for() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", "198.51.100.10");
        request.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.10");
        assertEquals("198.51.100.10", new RateLimitFilter().getClientIp(request));
    }

    @Test
    void uses_last_forwarded_for_entry_added_by_proxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.10");
        assertEquals("198.51.100.10", new RateLimitFilter().getClientIp(request));
    }

    @Test
    void spoofed_forwarded_for_does_not_reset_login_limit() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        int last = 0;
        for (int i = 0; i < 6; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.addHeader("CF-Connecting-IP", "198.51.100.10");
            request.addHeader("X-Forwarded-For", "10.0.0." + i);
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            last = response.getStatus();
        }
        assertEquals(429, last);
    }

    @Test
    void trusts_proxy_header_only_from_cloudflare_workers_when_no_secret() {
        RateLimitFilter filter = new RateLimitFilter();
        MockHttpServletRequest fromWorker = new MockHttpServletRequest();
        fromWorker.addHeader("CF-Connecting-IP", RateLimitFilter.CLOUDFLARE_WORKER_IP);
        fromWorker.addHeader(RateLimitFilter.PROXY_CLIENT_IP_HEADER, "203.0.113.5");
        assertEquals("203.0.113.5", filter.getClientIp(fromWorker));

        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.addHeader("CF-Connecting-IP", "198.51.100.10");
        direct.addHeader(RateLimitFilter.PROXY_CLIENT_IP_HEADER, "203.0.113.5");
        assertEquals("198.51.100.10", filter.getClientIp(direct));
    }

    @Test
    void requires_secret_when_configured() {
        RateLimitFilter filter = new RateLimitFilter();
        filter.setProxySecret("s3cret");

        MockHttpServletRequest noSecret = new MockHttpServletRequest();
        noSecret.addHeader("CF-Connecting-IP", RateLimitFilter.CLOUDFLARE_WORKER_IP);
        noSecret.addHeader(RateLimitFilter.PROXY_CLIENT_IP_HEADER, "203.0.113.5");
        assertEquals(RateLimitFilter.CLOUDFLARE_WORKER_IP, filter.getClientIp(noSecret));

        MockHttpServletRequest withSecret = new MockHttpServletRequest();
        withSecret.addHeader("CF-Connecting-IP", RateLimitFilter.CLOUDFLARE_WORKER_IP);
        withSecret.addHeader(RateLimitFilter.PROXY_CLIENT_IP_HEADER, "203.0.113.5");
        withSecret.addHeader(RateLimitFilter.PROXY_SECRET_HEADER, "s3cret");
        assertEquals("203.0.113.5", filter.getClientIp(withSecret));
    }
}
