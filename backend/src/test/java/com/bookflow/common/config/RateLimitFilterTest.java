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
        assertEquals("198.51.100.10", RateLimitFilter.getClientIp(request));
    }

    @Test
    void uses_last_forwarded_for_entry_added_by_proxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.10");
        assertEquals("198.51.100.10", RateLimitFilter.getClientIp(request));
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
}
