package com.bookflow.automation.event;

/** Eventos de citas que se envían a n8n. El valor es el nombre que viaja en el JSON. */
public enum AppointmentEventType {

    CREATED("appointment.created"),
    RESCHEDULED("appointment.rescheduled"),
    CANCELLED("appointment.cancelled"),
    COMPLETED("appointment.completed"),
    REMINDER("appointment.reminder");

    private final String value;

    AppointmentEventType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
