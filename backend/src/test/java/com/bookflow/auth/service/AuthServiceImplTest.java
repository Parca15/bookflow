package com.bookflow.auth.service;

import com.bookflow.auth.dto.request.LoginRequest;
import com.bookflow.auth.dto.request.RegisterRequest;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.entity.UserStatus;
import com.bookflow.auth.entity.Role;
import com.bookflow.auth.entity.PermissionModule;
import com.bookflow.auth.repository.UserRepository;
import com.bookflow.auth.repository.RoleRepository;
import com.bookflow.auth.security.JwtTokenProvider;
import com.bookflow.auth.service.impl.AuthServiceImpl;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.entity.CompanyStatus;
import com.bookflow.company.repository.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @org.mockito.Spy
    private com.bookflow.auth.security.LoginAttemptService loginAttemptService =
        new com.bookflow.auth.security.LoginAttemptService();

    @Mock
    private com.bookflow.employee.repository.EmployeeRepository employeeRepository;

    @InjectMocks
    private AuthServiceImpl authService;

    private Company company;
    private Role adminRole;

    @BeforeEach
    void setUp() {
        company = new Company();
        company.setId(1L);
        company.setBusinessName("Test Company");
        company.setStatus(CompanyStatus.ACTIVE);

        adminRole = Role.builder()
            .id(2L)
            .name("ADMIN")
            .displayName("Administrador")
            .level(80)
            .isSystem(true)
            .permissions(Set.of(PermissionModule.values()))
            .build();
    }

    @Test
    void register_success() {
        when(companyRepository.findById(1L))
            .thenReturn(Optional.of(company));
        when(roleRepository.findById(2L))
            .thenReturn(Optional.of(adminRole));
        when(userRepository.existsByEmailIgnoreCase(
            eq("admin@test.com")))
            .thenReturn(false);
        when(passwordEncoder.encode("123456"))
            .thenReturn("$2a$encoded");
        when(userRepository.save(any(User.class)))
            .thenAnswer(invocation -> {
                User u = invocation.getArgument(0);
                u.setId(1L);
                return u;
            });
        when(jwtTokenProvider.generateToken(
            eq("admin@test.com")))
            .thenReturn("mock-token");

        RegisterRequest request = new RegisterRequest();
        request.setCompanyId(1L);
        request.setEmail("admin@test.com");
        request.setPassword("123456");
        request.setFullName("Admin Test");
        request.setRoleId(2L);

        var response = authService.register(request);

        assertNotNull(response);
        assertEquals("mock-token", response.getToken());
        assertEquals("Bearer", response.getTokenType());
        assertEquals("admin@test.com", response.getEmail());
        assertEquals("ADMIN", response.getRole());
        assertEquals(1L, response.getCompanyId());
        assertEquals("Test Company", response.getCompanyName());
    }

    private Role employeeRole() {
        return Role.builder().id(5L).name("EMPLOYEE").displayName("Empleado").level(20)
            .isSystem(true).permissions(Set.of()).build();
    }

    private RegisterRequest employeeRequest(Long employeeId) {
        RegisterRequest request = new RegisterRequest();
        request.setCompanyId(1L);
        request.setEmail("emp@test.com");
        request.setPassword("Secret123");
        request.setFullName("Empleada");
        request.setRoleId(5L);
        request.setEmployeeId(employeeId);
        return request;
    }

    @Test
    void register_employee_role_requires_employee_link() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(roleRepository.findById(5L)).thenReturn(Optional.of(employeeRole()));

        var ex = assertThrows(com.bookflow.common.exception.BusinessException.class,
            () -> authService.register(employeeRequest(null)));
        assertTrue(ex.getMessage().contains("empleado"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_employee_role_links_employee_of_company() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(roleRepository.findById(5L)).thenReturn(Optional.of(employeeRole()));
        when(employeeRepository.findByIdAndCompanyId(30L, 1L))
            .thenReturn(Optional.of(new com.bookflow.employee.entity.Employee()));
        when(userRepository.existsByEmployeeId(30L)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setId(9L);
            return u;
        });

        authService.register(employeeRequest(30L));

        verify(userRepository).save(argThat(u -> Long.valueOf(30L).equals(u.getEmployeeId())));
    }

    @Test
    void register_employee_already_linked_is_rejected() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(roleRepository.findById(5L)).thenReturn(Optional.of(employeeRole()));
        when(employeeRepository.findByIdAndCompanyId(30L, 1L))
            .thenReturn(Optional.of(new com.bookflow.employee.entity.Employee()));
        when(userRepository.existsByEmployeeId(30L)).thenReturn(true);

        assertThrows(com.bookflow.common.exception.BusinessException.class,
            () -> authService.register(employeeRequest(30L)));
    }

    @Test
    void register_employee_of_other_company_is_rejected() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(roleRepository.findById(5L)).thenReturn(Optional.of(employeeRole()));
        when(employeeRepository.findByIdAndCompanyId(77L, 1L)).thenReturn(Optional.empty());

        assertThrows(com.bookflow.common.exception.ResourceNotFoundException.class,
            () -> authService.register(employeeRequest(77L)));
    }

    @Test
    void register_duplicate_email() {
        when(userRepository.existsByEmailIgnoreCase(
            eq("admin@test.com")))
            .thenReturn(true);

        RegisterRequest request = new RegisterRequest();
        request.setCompanyId(1L);
        request.setEmail("admin@test.com");
        request.setPassword("123456");
        request.setFullName("Admin Test");
        request.setRoleId(2L);

        assertThrows(
            ResourceAlreadyExistsException.class,
            () -> authService.register(request)
        );
    }

    @Test
    void register_company_not_found() {
        when(companyRepository.findById(99L))
            .thenReturn(Optional.empty());

        RegisterRequest request = new RegisterRequest();
        request.setCompanyId(99L);
        request.setEmail("admin@test.com");
        request.setPassword("123456");
        request.setFullName("Admin Test");
        request.setRoleId(2L);

        assertThrows(ResourceNotFoundException.class,
            () -> authService.register(request));
    }

    @Test
    void login_success() {
        Authentication auth = mock(Authentication.class);

        when(authenticationManager.authenticate(
            any(UsernamePasswordAuthenticationToken.class)))
            .thenReturn(auth);
        when(jwtTokenProvider.generateToken(auth))
            .thenReturn("mock-token");

        User user = new User();
        user.setId(1L);
        user.setEmail("admin@test.com");
        user.setFullName("Admin Test");
        user.setRole(adminRole);
        user.setCompany(company);

        when(userRepository.findByEmail("admin@test.com"))
            .thenReturn(Optional.of(user));

        LoginRequest request = new LoginRequest();
        request.setEmail("admin@test.com");
        request.setPassword("123456");

        var response = authService.login(request);

        assertNotNull(response);
        assertEquals("mock-token", response.getToken());
        assertEquals("admin@test.com", response.getEmail());
        assertEquals("Admin Test", response.getFullName());
    }

    @Test
    void login_user_not_found() {
        Authentication auth = mock(Authentication.class);

        when(authenticationManager.authenticate(
            any(UsernamePasswordAuthenticationToken.class)))
            .thenReturn(auth);
        when(jwtTokenProvider.generateToken(auth))
            .thenReturn("mock-token");
        when(userRepository.findByEmail("unknown@test.com"))
            .thenReturn(Optional.empty());

        LoginRequest request = new LoginRequest();
        request.setEmail("unknown@test.com");
        request.setPassword("123456");

        assertThrows(ResourceNotFoundException.class,
            () -> authService.login(request));
    }
}
