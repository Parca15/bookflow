package com.bookflow.automation.event;

/** Evento interno de Spring publicado cuando una cita cambia. */
public record AppointmentChangedEvent(
    Long appointmentId,
    Long companyId,
    AppointmentEventType type,
    // Profesional que tenía la cita antes, solo cuando se la pasaron a otro.
    Long previousEmployeeId
) {

    public AppointmentChangedEvent(Long appointmentId, Long companyId, AppointmentEventType type) {
        this(appointmentId, companyId, type, null);
    }
}
