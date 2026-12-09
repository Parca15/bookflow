package com.bookflow.common.security;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.employee.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifica que los recursos referenciados por id (sin companyId en la URL)
 * pertenezcan a la empresa del usuario autenticado. Si no pertenecen,
 * responde 404 para no revelar que existen en otra empresa.
 */
@Component
@RequiredArgsConstructor
public class TenantGuard {

    private final CurrentUserService currentUserService;
    private final EmployeeRepository employeeRepository;
    private final ClientRepository clientRepository;

    @Transactional(readOnly = true)
    public void requireEmployeeOfCurrentCompany(Long employeeId) {
        Long companyId = currentCompanyId();
        if (companyId == null) {
            return;
        }
        boolean owned = employeeRepository.findById(employeeId)
            .map(e -> e.getCompany() != null && companyId.equals(e.getCompany().getId()))
            .orElse(false);
        if (!owned) {
            throw new ResourceNotFoundException("No se encontró el empleado con id: " + employeeId);
        }
    }

    @Transactional(readOnly = true)
    public void requireClientOfCurrentCompany(Long clientId) {
        Long companyId = currentCompanyId();
        if (companyId == null) {
            return;
        }
        boolean owned = clientRepository.findById(clientId)
            .map(c -> c.getCompany() != null && companyId.equals(c.getCompany().getId()))
            .orElse(false);
        if (!owned) {
            throw new ResourceNotFoundException("No se encontró el cliente con id: " + clientId);
        }
    }

    // Mismo criterio que TenantFilter: un usuario sin empresa no está restringido.
    private Long currentCompanyId() {
        User user = currentUserService.getCurrentUser();
        Company company = user.getCompany();
        return company == null ? null : company.getId();
    }
}
