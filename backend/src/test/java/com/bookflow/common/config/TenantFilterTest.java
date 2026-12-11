package com.bookflow.common.config;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.repository.UserRepository;
import com.bookflow.company.entity.Company;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regresión: "/api/v1/companies" estaba en la lista de rutas exentas y se comparaba
 * con startsWith, así que cualquier usuario podía leer clientes, reportes, pagos,
 * etc. de otra empresa cambiando el id en /api/v1/companies/{id}/...
 */
class TenantFilterTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final TenantFilter filter = new TenantFilter(userRepository);

    @BeforeEach
    void loginAsAdminOfCompany2() {
        Company company = new Company();
        company.setId(2L);
        User user = new User();
        user.setEmail("admin@empresa2.com");
        user.setCompany(company);
        when(userRepository.findByEmailWithRole("admin@empresa2.com")).thenReturn(Optional.of(user));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken("admin@empresa2.com", null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/v1/companies/1",
        "/api/v1/companies/1/clients",
        "/api/v1/companies/1/reports/dashboard",
        "/api/v1/companies/1/payments/appointment/5",
        "/api/v1/companies/1/integrations/n8n",
        "/api/v1/appointments/company/1"
    })
    void blocks_other_company(String path) throws Exception {
        MockHttpServletResponse response = run(path);
        assertEquals(403, response.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/v1/companies/2/clients",
        "/api/v1/appointments/company/2",
        "/api/v1/companies",
        "/api/v1/auth/me"
    })
    void allows_own_company_and_paths_without_company(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest(), "la petición debe seguir su curso");
    }

    private MockHttpServletResponse run(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertNull(chain.getRequest(), "la petición no debe llegar al controlador");
        return response;
    }

    @org.junit.jupiter.api.Test
    void reuses_the_user_already_loaded_in_this_request() throws Exception {
        Company company = new Company();
        company.setId(2L);
        User loaded = new User();
        loaded.setEmail("admin@empresa2.com");
        loaded.setCompany(company);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/companies/1/clients");
        request.setAttribute(com.bookflow.auth.service.UserDetailsServiceImpl.CURRENT_USER_ATTRIBUTE, loaded);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());

        // Sigue bloqueando otra empresa, pero sin una segunda consulta del usuario.
        assertEquals(403, response.getStatus());
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never())
            .findByEmailWithRole(org.mockito.ArgumentMatchers.anyString());
    }

    private void loginAsSuperAdminOfCompany2() {
        Company company = new Company();
        company.setId(2L);
        com.bookflow.auth.entity.Role role = new com.bookflow.auth.entity.Role();
        role.setLevel(100);
        User user = new User();
        user.setEmail("root@empresa2.com");
        user.setCompany(company);
        user.setRole(role);
        when(userRepository.findByEmailWithRole("root@empresa2.com")).thenReturn(Optional.of(user));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken("root@empresa2.com", null, List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/v1/companies/1",
        "/api/v1/companies/1/permanent",
        "/api/v1/companies/1/activate"
    })
    void super_admin_manages_other_companies(String path) throws Exception {
        loginAsSuperAdminOfCompany2();
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest(), "la petición debe seguir su curso");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/v1/companies/1/clients",
        "/api/v1/companies/1/payments/appointment/5"
    })
    void super_admin_still_blocked_from_other_company_data(String path) throws Exception {
        loginAsSuperAdminOfCompany2();
        assertEquals(403, run(path).getStatus());
    }

    @org.junit.jupiter.api.Test
    void admin_cannot_manage_other_company() throws Exception {
        assertEquals(403, run("/api/v1/companies/1/permanent").getStatus());
    }
}
