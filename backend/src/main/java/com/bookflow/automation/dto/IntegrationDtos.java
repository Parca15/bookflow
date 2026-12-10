package com.bookflow.automation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Peticiones y respuestas de la API que consume n8n. */
public final class IntegrationDtos {

    private IntegrationDtos() {
    }

    public record ContextResponse(
        Long companyId,
        String companyName,
        String companyPhone,
        String timezone,
        LocalDate today,
        LocalTime now,
        List<ServiceItem> services,
        List<EmployeeItem> employees
    ) {
    }

    public record ServiceItem(Long id, String name, BigDecimal price, Integer durationMinutes) {
    }

    /** Cita en la agenda de un profesional, para mostrársela por WhatsApp. */
    public record AgendaItem(
        Long id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        String clientName,
        String clientPhone,
        List<String> services
    ) {
    }

    public record EmployeeItem(Long id, String name, String position) {
    }

    public record Slot(Long employeeId, String employeeName, LocalTime startTime, LocalTime endTime) {
    }

    public record AvailabilityResponse(
        LocalDate date,
        int durationMinutes,
        List<ServiceItem> services,
        List<Slot> slots
    ) {
    }

    public record ClientItem(Long id, String name, String phone, String whatsapp) {
    }

    public record CreateAppointmentRequest(
        @NotBlank @Size(max = 30) String phone,
        @NotBlank @Size(max = 200) String name,
        @NotEmpty List<@NotNull Long> catalogIds,
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        Long employeeId,
        @Size(max = 500) String notes
    ) {
    }

    public record CancelAppointmentRequest(
        @NotBlank @Size(max = 30) String phone
    ) {
    }

    public record BookedAppointment(
        Long id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        String status,
        String employeeName,
        List<String> services,
        BigDecimal totalPrice
    ) {
    }
}
