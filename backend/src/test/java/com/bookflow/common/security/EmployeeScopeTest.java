package com.bookflow.common.security;

import com.bookflow.auth.entity.Role;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeScopeTest {

    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final EmployeeScope scope = new EmployeeScope(currentUserService);

    private void currentUser(String role, Long employeeId) {
        User user = new User();
        user.setRole(Role.builder().name(role).level(20).build());
        user.setEmployeeId(employeeId);
        when(currentUserService.getCurrentUser()).thenReturn(user);
    }

    @Test
    void other_roles_are_not_restricted() {
        currentUser("RECEPTIONIST", null);
        assertNull(scope.restrictedEmployeeId());
    }

    @Test
    void employee_is_restricted_to_linked_employee() {
        currentUser("EMPLOYEE", 12L);
        assertEquals(12L, scope.restrictedEmployeeId());
    }

    @Test
    void employee_without_link_sees_nothing() {
        currentUser("EMPLOYEE", null);
        assertEquals(EmployeeScope.NO_EMPLOYEE, scope.restrictedEmployeeId());
    }
}
