package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.automation.dto.IntegrationDtos.Slot;
import com.bookflow.employee.entity.Employee;

import java.time.LocalTime;
import java.util.List;

public final class IntegrationApiServiceTestAccess {
    private IntegrationApiServiceTestAccess() {
    }

    public static List<Slot> slots(
        Employee employee, LocalTime from, LocalTime to, int duration, int step, LocalTime earliest,
        List<Appointment> busy
    ) {
        return IntegrationApiService.slotsInRange(employee, from, to, duration, step, earliest, busy);
    }
}
