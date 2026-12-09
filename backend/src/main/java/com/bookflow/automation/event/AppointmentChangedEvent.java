package com.bookflow.automation.event;

/** Evento interno de Spring publicado cuando una cita cambia. */
public record AppointmentChangedEvent(
    Long appointmentId,
    Long companyId,
    AppointmentEventType type
) {
}
