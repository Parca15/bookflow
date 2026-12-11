package com.bookflow.appointment.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;

import com.bookflow.appointment.dto.request.ApplyCouponRequest;
import com.bookflow.appointment.dto.request.CreateAppointmentRequest;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.common.security.EmployeeScope;
import com.bookflow.common.security.TenantGuard;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final TenantGuard tenantGuard;
    private final EmployeeScope employeeScope;

    @PostMapping("/company/{companyId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<AppointmentResponse> create(
        @PathVariable Long companyId,
        @Valid @RequestBody CreateAppointmentRequest request
    ) {

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(
                appointmentService.create(
                    companyId,
                    request
                )
            );
    }

    @GetMapping("/company/{companyId}/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST') or hasRole('EMPLOYEE')")
    public ResponseEntity<AppointmentResponse> findById(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {

        return ResponseEntity.ok(findVisible(companyId, id));
    }

    @GetMapping("/employee/{employeeId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<List<AppointmentResponse>>
    findAllByEmployeeAndDate(
        @PathVariable Long employeeId,
        @RequestParam LocalDate appointmentDate
    ) {

        tenantGuard.requireEmployeeOfCurrentCompany(employeeId);

        return ResponseEntity.ok(
            appointmentService.findAllByEmployeeAndDate(
                employeeId,
                appointmentDate
            )
        );
    }

    @GetMapping("/client/{clientId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<List<AppointmentResponse>>
    findAllByClient(
        @PathVariable Long clientId
    ) {

        tenantGuard.requireClientOfCurrentCompany(clientId);

        return ResponseEntity.ok(
            appointmentService.findAllByClient(clientId)
        );
    }

    @GetMapping("/company/{companyId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST') or hasRole('EMPLOYEE')")
    public ResponseEntity<List<AppointmentResponse>>
    findAllByCompanyAndDate(
        @PathVariable Long companyId,
        @RequestParam(required = false) LocalDate appointmentDate,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {

        // Con from y to se devuelven solo las citas de ese rango (lo que usa el calendario);
        // sin ellos se mantiene el comportamiento anterior.
        if (from != null && to != null) {
            return ResponseEntity.ok(onlyVisible(
                appointmentService.findAllByCompanyAndDateRange(companyId, from, to)
            ));
        }

        return ResponseEntity.ok(onlyVisible(
            appointmentService.findAllByCompanyAndDate(
                companyId,
                appointmentDate
            )
        ));
    }

    /** Citas para la pantalla de Pagos, paginadas (por defecto las que tienen saldo pendiente). */
    @GetMapping("/company/{companyId}/paged")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<Page<AppointmentResponse>> findPageForPayments(
        @PathVariable Long companyId,
        @RequestParam(defaultValue = "payable") String filter,
        @PageableDefault(size = 24) Pageable pageable
    ) {
        return ResponseEntity.ok(
            appointmentService.findPageForPayments(companyId, filter, pageable)
        );
    }

    @PutMapping("/company/{companyId}/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<AppointmentResponse> update(
        @PathVariable Long companyId,
        @PathVariable Long id,
        @Valid @RequestBody UpdateAppointmentRequest request
    ) {

        return ResponseEntity.ok(
            appointmentService.update(
                companyId,
                id,
                request
            )
        );
    }

    @PatchMapping("/company/{companyId}/{id}/complete")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST') or hasRole('EMPLOYEE')")
    public ResponseEntity<Void> complete(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {

        // Un empleado solo puede completar sus propias citas.
        findVisible(companyId, id);
        appointmentService.complete(companyId, id);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/company/{companyId}/{id}/coupon")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<AppointmentResponse> applyCoupon(
        @PathVariable Long companyId,
        @PathVariable Long id,
        @Valid @RequestBody ApplyCouponRequest request
    ) {

        return ResponseEntity.ok(
            appointmentService.applyCoupon(
                companyId,
                id,
                request
            )
        );
    }

    @DeleteMapping("/company/{companyId}/{id}/coupon")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<AppointmentResponse> removeCoupon(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {

        return ResponseEntity.ok(
            appointmentService.removeCoupon(
                companyId,
                id
            )
        );
    }

    @PatchMapping("/company/{companyId}/{id}/cancel")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public ResponseEntity<Void> cancel(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {

        appointmentService.cancel(companyId, id);

        return ResponseEntity.noContent().build();
    }

    /** La cita, si el usuario actual puede verla (un empleado solo ve las suyas). */
    private AppointmentResponse findVisible(Long companyId, Long id) {
        AppointmentResponse appointment = appointmentService.findById(companyId, id);
        Long onlyEmployee = employeeScope.restrictedEmployeeId();
        if (onlyEmployee != null && !onlyEmployee.equals(appointment.getEmployeeId())) {
            throw new ResourceNotFoundException("No se encontró la cita con id: " + id);
        }
        return appointment;
    }

    private List<AppointmentResponse> onlyVisible(List<AppointmentResponse> appointments) {
        Long onlyEmployee = employeeScope.restrictedEmployeeId();
        if (onlyEmployee == null) {
            return appointments;
        }
        return appointments.stream()
            .filter(a -> onlyEmployee.equals(a.getEmployeeId()))
            .toList();
    }
}
