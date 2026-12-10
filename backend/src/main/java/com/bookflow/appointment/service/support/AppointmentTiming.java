package com.bookflow.appointment.service.support;

import com.bookflow.appointment.entity.Appointment;

import java.time.LocalDateTime;

/** Reglas de tiempo de una cita (en la zona horaria del negocio, la del servidor). */
public final class AppointmentTiming {

    private AppointmentTiming() {
    }

    /** true si la hora de inicio de la cita ya llegó. */
    public static boolean hasStarted(Appointment appointment, LocalDateTime now) {
        if (appointment.getAppointmentDate() == null || appointment.getStartTime() == null) {
            return false;
        }
        LocalDateTime start = appointment.getAppointmentDate().atTime(appointment.getStartTime());
        return !start.isAfter(now);
    }
}
