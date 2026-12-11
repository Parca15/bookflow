package com.bookflow.appointment.controller;

import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.common.security.EmployeeScope;
import com.bookflow.common.security.TenantGuard;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AppointmentControllerEmployeeScopeTest {

    private final AppointmentService service = mock(AppointmentService.class);
    private final EmployeeScope scope = mock(EmployeeScope.class);
    private final AppointmentController controller =
        new AppointmentController(service, mock(TenantGuard.class), scope);

    private static AppointmentResponse apt(long id, long employeeId) {
        AppointmentResponse r = new AppointmentResponse();
        r.setId(id);
        r.setEmployeeId(employeeId);
        return r;
    }

    @Test
    void employee_only_sees_own_appointments() {
        when(scope.restrictedEmployeeId()).thenReturn(5L);
        LocalDate day = LocalDate.of(2026, 12, 11);
        when(service.findAllByCompanyAndDateRange(1L, day, day)).thenReturn(List.of(apt(1, 5), apt(2, 6)));

        var body = controller.findAllByCompanyAndDate(1L, null, day, day).getBody();

        assertEquals(1, body.size());
        assertEquals(1L, body.get(0).getId());
    }

    @Test
    void other_roles_see_all() {
        when(scope.restrictedEmployeeId()).thenReturn(null);
        LocalDate day = LocalDate.of(2026, 12, 11);
        when(service.findAllByCompanyAndDate(1L, day)).thenReturn(List.of(apt(1, 5), apt(2, 6)));

        assertEquals(2, controller.findAllByCompanyAndDate(1L, day, null, null).getBody().size());
    }

    @Test
    void employee_cannot_complete_another_employees_appointment() {
        when(scope.restrictedEmployeeId()).thenReturn(5L);
        when(service.findById(1L, 2L)).thenReturn(apt(2, 6));

        assertThrows(ResourceNotFoundException.class, () -> controller.complete(1L, 2L));
        verify(service, never()).complete(anyLong(), anyLong());
    }

    @Test
    void employee_completes_own_appointment() {
        when(scope.restrictedEmployeeId()).thenReturn(5L);
        when(service.findById(1L, 1L)).thenReturn(apt(1, 5));

        controller.complete(1L, 1L);
        verify(service).complete(1L, 1L);
    }
}
