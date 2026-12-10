package com.bookflow.automation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
        List<EmployeeItem> employees,
        /** Cómo pagar el abono (Nequi, cuenta, etc.), configurado en Configuración del negocio. */
        String depositInstructions,
        /** Dirección, horario de atención y WhatsApp de contacto del negocio (pueden ser null). */
        String address,
        String businessHours,
        String contactWhatsapp
    ) {
    }

    /** depositAmount es el abono que exige el servicio para agendar; null si no exige. */
    public record ServiceItem(
        Long id,
        String name,
        BigDecimal price,
        Integer durationMinutes,
        BigDecimal depositAmount
    ) {
    }

    /** Lo que hace falta para mover una cita: sus servicios, duración y profesional. */
    public record MoveInfo(
        Long id,
        List<Long> catalogIds,
        int durationMinutes,
        Long employeeId,
        String employeeName,
        LocalDate date,
        LocalTime startTime,
        List<String> services
    ) {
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

    /** serviceIds vacío = hace todos los servicios. */
    public record EmployeeItem(Long id, String name, String position, List<Long> serviceIds) {

        public boolean offers(Long catalogId) {
            return serviceIds == null || serviceIds.isEmpty() || serviceIds.contains(catalogId);
        }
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
        BigDecimal totalPrice,
        /** Abono que exigen los servicios de la cita (0 si ninguno). */
        BigDecimal depositRequired,
        /** Si el abono no se registra antes de esta hora, la cita se cancela sola (null = no). */
        LocalDateTime depositDueAt
    ) {
    }
}
