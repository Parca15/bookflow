package com.bookflow.common.security;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.client.entity.Client;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TenantGuardTest {

    @Mock private CurrentUserService currentUserService;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private ClientRepository clientRepository;

    @InjectMocks
    private TenantGuard tenantGuard;

    private static Company company(Long id) {
        Company c = new Company();
        c.setId(id);
        return c;
    }

    private void loggedInAs(Long companyId) {
        User user = new User();
        user.setCompany(companyId == null ? null : company(companyId));
        when(currentUserService.getCurrentUser()).thenReturn(user);
    }

    @Test
    void employeeOfSameCompany_isAllowed() {
        loggedInAs(1L);
        Employee e = new Employee();
        e.setCompany(company(1L));
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));

        assertDoesNotThrow(() -> tenantGuard.requireEmployeeOfCurrentCompany(5L));
    }

    @Test
    void employeeOfOtherCompany_isRejectedAsNotFound() {
        loggedInAs(1L);
        Employee e = new Employee();
        e.setCompany(company(2L));
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));

        assertThrows(ResourceNotFoundException.class, () -> tenantGuard.requireEmployeeOfCurrentCompany(5L));
    }

    @Test
    void missingEmployee_isRejected() {
        loggedInAs(1L);
        when(employeeRepository.findById(5L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> tenantGuard.requireEmployeeOfCurrentCompany(5L));
    }

    @Test
    void clientOfOtherCompany_isRejectedAsNotFound() {
        loggedInAs(1L);
        Client c = new Client();
        c.setCompany(company(2L));
        when(clientRepository.findById(7L)).thenReturn(Optional.of(c));

        assertThrows(ResourceNotFoundException.class, () -> tenantGuard.requireClientOfCurrentCompany(7L));
    }

    @Test
    void userWithoutCompany_isNotRestricted() {
        loggedInAs(null);

        assertDoesNotThrow(() -> tenantGuard.requireClientOfCurrentCompany(7L));
        verifyNoInteractions(clientRepository);
    }
}
