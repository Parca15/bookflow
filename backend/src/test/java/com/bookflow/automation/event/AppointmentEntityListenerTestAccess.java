package com.bookflow.automation.event;

import com.bookflow.appointment.entity.Appointment;

public final class AppointmentEntityListenerTestAccess {
    private AppointmentEntityListenerTestAccess() {
    }

    public static AppointmentEventType detect(Appointment appointment) {
        return AppointmentEntityListener.detectChange(appointment);
    }
}
