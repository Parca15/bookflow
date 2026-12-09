package com.bookflow.auth.service;

import com.bookflow.auth.entity.Role;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.entity.UserStatus;
import com.bookflow.auth.repository.RoleRepository;
import com.bookflow.auth.repository.UserRepository;
import com.bookflow.auth.security.JwtTokenProvider;
import com.bookflow.auth.service.impl.AuthServiceImpl;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserManagementAuthorizationTest {

    @Mock private UserRepository userRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private AuthServiceImpl authService;

    private static User user(Long id, Long companyId, int level) {
        Company company = new Company();
        company.setId(companyId);
        return User.builder()
            .id(id)
            .company(company)
            .role(Role.builder().level(level).build())
            .status(UserStatus.ACTIVE)
            .build();
    }

    private void given(User... users) {
        for (User u : users) {
            when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }
    }

    @Test
    void admin_canDeactivateLowerUserOfSameCompany() {
        User admin = user(1L, 1L, 80);
        User employee = user(2L, 1L, 20);
        given(admin, employee);

        authService.deactivateUser(2L, 1L);

        assertEquals(UserStatus.INACTIVE, employee.getStatus());
        verify(userRepository).save(employee);
    }

    @Test
    void admin_cannotDeactivateUserOfOtherCompany() {
        given(user(1L, 1L, 80), user(2L, 2L, 20));

        assertThrows(ResourceNotFoundException.class, () -> authService.deactivateUser(2L, 1L));
        verify(userRepository, never()).save(any());
    }

    @Test
    void admin_cannotDeleteUserWithSameOrHigherLevel() {
        given(user(1L, 1L, 80), user(2L, 1L, 80));

        assertThrows(BusinessException.class, () -> authService.deleteUser(2L, 1L));
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void admin_cannotActivateUserOfOtherCompany() {
        given(user(1L, 1L, 80), user(2L, 2L, 20));

        assertThrows(ResourceNotFoundException.class, () -> authService.activateUser(2L, 1L));
        verify(userRepository, never()).save(any());
    }

    @Test
    void superAdmin_canManageUsersOfAnyCompany() {
        User superAdmin = user(1L, 1L, 100);
        User other = user(2L, 2L, 80);
        other.setStatus(UserStatus.INACTIVE);
        given(superAdmin, other);

        authService.activateUser(2L, 1L);

        assertEquals(UserStatus.ACTIVE, other.getStatus());
    }
}
