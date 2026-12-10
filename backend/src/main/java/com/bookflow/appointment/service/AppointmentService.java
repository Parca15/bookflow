package com.bookflow.appointment.service;

import com.bookflow.appointment.dto.request.ApplyCouponRequest;
import com.bookflow.appointment.dto.request.CreateAppointmentRequest;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;

import java.time.LocalDate;
import java.util.List;

public interface AppointmentService {

    AppointmentResponse create(
        Long companyId,
        CreateAppointmentRequest request
    );

    /**
     * Igual que {@link #create}, pero deja agendar sin abono aunque algún servicio lo exija:
     * la cita queda con el abono pendiente para que el negocio lo registre después.
     * La usan los canales donde el cliente agenda solo (bot de WhatsApp, API de n8n).
     */
    AppointmentResponse createWithPendingDeposit(
        Long companyId,
        CreateAppointmentRequest request
    );

    AppointmentResponse findById(
        Long companyId,
        Long id
    );

    List<AppointmentResponse> findAllByEmployeeAndDate(
        Long employeeId,
        LocalDate appointmentDate
    );

    List<AppointmentResponse> findAllByClient(
        Long clientId
    );

    List<AppointmentResponse> findAllByCompanyAndDate(
        Long companyId,
        LocalDate appointmentDate
    );

    /** Citas de la empresa entre dos fechas (incluidas), ordenadas por fecha y hora. */
    List<AppointmentResponse> findAllByCompanyAndDateRange(
        Long companyId,
        LocalDate from,
        LocalDate to
    );

    AppointmentResponse update(
        Long companyId,
        Long id,
        UpdateAppointmentRequest request
    );

    AppointmentResponse applyCoupon(
        Long companyId,
        Long id,
        ApplyCouponRequest request
    );

    AppointmentResponse removeCoupon(
        Long companyId,
        Long id
    );

    void complete(
        Long companyId,
        Long id
    );

    void cancel(
        Long companyId,
        Long id
    );

    /**
     * Citas para la pantalla de Pagos, paginadas.
     *
     * @param filter {@code payable} (con saldo pendiente), {@code all}, o un estado
     *               ({@code SCHEDULED}, {@code COMPLETED}, {@code CANCELLED}).
     */
    org.springframework.data.domain.Page<AppointmentResponse> findPageForPayments(
        Long companyId,
        String filter,
        org.springframework.data.domain.Pageable pageable
    );
}
