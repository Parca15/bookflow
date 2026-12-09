package com.bookflow.automation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

/** Cuerpo JSON que recibe n8n por cada evento de cita. */
public record AppointmentEventPayload(
    String event,
    String eventId,
    OffsetDateTime occurredAt,
    Company company,
    Appointment appointment
) {

    public record Company(
        Long id,
        String name,
        String phone,
        String whatsappPhoneNumberId,
        String address
    ) {
    }

    public record Appointment(
        Long id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        String status,
        String source,
        String notes,
        Person client,
        Person employee,
        List<Service> services,
        BigDecimal totalPrice
    ) {
    }

    public record Person(
        Long id,
        String name,
        String phone,
        String whatsapp
    ) {
    }

    public record Service(
        String name,
        BigDecimal price,
        Integer durationMinutes
    ) {
    }
}
