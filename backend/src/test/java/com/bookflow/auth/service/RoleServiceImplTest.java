package com.bookflow.auth.service;

import com.bookflow.auth.dto.request.CreateRoleRequest;
import com.bookflow.auth.dto.request.UpdateRoleRequest;
import com.bookflow.auth.entity.PermissionModule;
import com.bookflow.auth.entity.Role;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.repository.RoleRepository;
import com.bookflow.auth.repository.UserRepository;
import com.bookflow.auth.service.impl.RoleServiceImpl;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoleServiceImplTest {

    @Mock private RoleRepository roleRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private RoleServiceImpl roleService;

    private User admin;

    private static Company company(Long id) {
        Company c = new Company();
        c.setId(id);
        return c;
    }

    private static Role role(Long id, Long companyId, int level, boolean system) {
        return Role.builder()
            .id(id)
            .name("R" + id)
            .displayName("R" + id)
            .level(level)
            .isSystem(system)
            .company(companyId == null ? null : company(companyId))
            .permissions(new HashSet<>(Set.of(PermissionModule.values())))
            .build();
    }

    @BeforeEach
    void setUp() {
        admin = User.builder()
            .id(1L)
            .company(company(1L))
            .role(role(2L, null, 80, true))
            .build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void admin_cannotEditSystemRole() {
        when(roleRepository.findById(3L)).thenReturn(Optional.of(role(3L, null, 60, true)));
        UpdateRoleRequest req = new UpdateRoleRequest();
        req.setDisplayName("Hackeado");

        assertThrows(BusinessException.class, () -> roleService.updateRole(3L, req, 1L));
        verify(roleRepository, never()).save(any());
    }

    @Test
    void admin_cannotEditRoleOfOtherCompany() {
        when(roleRepository.findById(9L)).thenReturn(Optional.of(role(9L, 2L, 30, false)));

        assertThrows(BusinessException.class, () -> roleService.updateRole(9L, new UpdateRoleRequest(), 1L));
    }

    @Test
    void admin_cannotEditRoleWithHigherLevel() {
        when(roleRepository.findById(9L)).thenReturn(Optional.of(role(9L, 1L, 90, false)));

        assertThrows(BusinessException.class, () -> roleService.updateRole(9L, new UpdateRoleRequest(), 1L));
    }

    @Test
    void admin_canEditOwnCompanyLowerRole() {
        Role custom = role(9L, 1L, 30, false);
        when(roleRepository.findById(9L)).thenReturn(Optional.of(custom));
        UpdateRoleRequest req = new UpdateRoleRequest();
        req.setDisplayName("Estilista senior");

        roleService.updateRole(9L, req, 1L);

        assertEquals("Estilista senior", custom.getDisplayName());
    }

    @Test
    void admin_cannotDeleteRoleOfOtherCompany() {
        when(roleRepository.findById(9L)).thenReturn(Optional.of(role(9L, 2L, 30, false)));
        when(userRepository.countByRoleId(9L)).thenReturn(0L);

        assertThrows(BusinessException.class, () -> roleService.deleteRole(9L, 1L));
        verify(roleRepository, never()).deleteById(any());
    }

    @Test
    void admin_cannotCreateRoleInOtherCompany() {
        CreateRoleRequest req = new CreateRoleRequest();
        req.setName("NUEVO");
        req.setLevel(10);

        assertThrows(BusinessException.class, () -> roleService.createRole(2L, req, 1L));
        verify(roleRepository, never()).save(any());
    }

    @Test
    void admin_cannotListRolesOfOtherCompany() {
        assertThrows(BusinessException.class, () -> roleService.getAllRoles(2L, 1L));
    }

    @Test
    void admin_listsOwnCompanyRoles() {
        when(roleRepository.findByCompanyIdOrCompanyIdIsNull(1L))
            .thenReturn(List.of(role(9L, 1L, 30, false), role(2L, null, 80, true)));

        assertEquals(1, roleService.getAllRoles(1L, 1L).size());
    }

    @Test
    void admin_cannotReadRoleOfOtherCompany() {
        when(roleRepository.findById(9L)).thenReturn(Optional.of(role(9L, 2L, 30, false)));

        assertThrows(BusinessException.class, () -> roleService.getRoleById(9L, 1L));
    }
}
