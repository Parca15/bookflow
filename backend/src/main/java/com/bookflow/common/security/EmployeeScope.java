package com.bookflow.common.security;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Un usuario con rol Empleado solo ve y gestiona sus propias citas y los
 * clientes que ha atendido o tiene agendados. Los demás roles no se restringen.
 */
@Component
@RequiredArgsConstructor
public class EmployeeScope {

    /** Valor para un empleado sin ficha vinculada: no coincide con ninguna cita. */
    public static final long NO_EMPLOYEE = -1L;

    private final CurrentUserService currentUserService;

    /**
     * Id de la ficha de empleado a la que se limita el usuario actual, o null si
     * no tiene restricción. Un empleado sin ficha vinculada recibe NO_EMPLOYEE.
     */
    @Transactional(readOnly = true)
    public Long restrictedEmployeeId() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() == null || !"EMPLOYEE".equals(user.getRole().getName())) {
            return null;
        }
        return user.getEmployeeId() != null ? user.getEmployeeId() : NO_EMPLOYEE;
    }
}
