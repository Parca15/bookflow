package com.bookflow.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
    "cors.allowed-origins=https://app.example.com",
    "management.endpoint.health.probes.enabled=true"
})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpoint_isPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk());
    }

    @Test
    void livenessEndpoint_isPublic() throws Exception {
        // Lo usa el keep-alive de Render: debe responder sin token.
        mockMvc.perform(get("/actuator/health/liveness"))
            .andExpect(status().isOk());
    }

    @Test
    void unauthenticatedRequest_fromUnknownOrigin_doesNotGetCorsHeader() throws Exception {
        mockMvc.perform(get("/api/v1/clients").header("Origin", "https://evil.example.com"))
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void unauthenticatedRequest_fromAllowedOrigin_returns401WithCorsHeader() throws Exception {
        mockMvc.perform(get("/api/v1/clients").header("Origin", "https://app.example.com"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string("Access-Control-Allow-Origin", "https://app.example.com"));
    }

    @Test
    void preflight_isCachedByTheBrowser() throws Exception {
        // Sin Access-Control-Max-Age el navegador repite el OPTIONS antes de cada llamada.
        mockMvc.perform(options("/api/v1/companies/1/reports/dashboard")
                .header("Origin", "https://app.example.com")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Max-Age", "7200"));
    }
}
