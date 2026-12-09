package com.bookflow.appointment.service.support;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.client.entity.Client;
import com.bookflow.client.entity.ClientStatus;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.entity.EmployeeStatus;
import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import com.bookflow.schedule.entity.ScheduleStatus;
import com.bookflow.schedule.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Reglas de negocio de una cita: pertenencia a la empresa, estados activos,
 * fecha, horario del empleado, solapamientos y transiciones de estado.
 * Todas lanzan {@link IllegalArgumentException} con el mensaje para el usuario.
 */
@Component
@RequiredArgsConstructor
public class AppointmentValidator {

    private final AppointmentRepository appointmentRepository;
    private final ScheduleRepository scheduleRepository;

    public void validateClientCompany(Client client, Long companyId) {
        if (!client.getCompany().getId().equals(companyId)) {
            throw new IllegalArgumentException(
                "El cliente no pertenece a la empresa."
            );
        }
    }

    public void validateEmployeeCompany(Employee employee, Long companyId) {
        if (!employee.getCompany().getId().equals(companyId)) {
            throw new IllegalArgumentException(
                "El empleado no pertenece a la empresa."
            );
        }
    }

    public void validateClientActive(Client client) {
        if (client.getStatus() != ClientStatus.ACTIVE) {
            throw new IllegalArgumentException(
                "El cliente seleccionado no está activo."
            );
        }
    }

    public void validateEmployeeActive(Employee employee) {
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new IllegalArgumentException(
                "El empleado seleccionado no está activo."
            );
        }
    }

    public void validateCatalogCompany(Catalog catalog, Long companyId) {
        if (!catalog.getCompany().getId().equals(companyId)) {
            throw new IllegalArgumentException(
                "El servicio no pertenece a la empresa."
            );
        }

        if (
            catalog.getStatus() == null
                || !"ACTIVE".equals(catalog.getStatus().name())
        ) {
            throw new IllegalArgumentException(
                "El servicio seleccionado no está activo."
            );
        }
    }

    public void validateAppointmentDate(LocalDate appointmentDate) {
        if (appointmentDate.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException(
                "La fecha de la cita no puede ser anterior a hoy."
            );
        }
    }

    public void validateTimeRange(LocalTime startTime, LocalTime endTime) {
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException(
                "La hora de finalización debe ser posterior a la hora de inicio."
            );
        }
    }

    public void validateEmployeeSchedule(
        Long employeeId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime
    ) {
        ScheduleDay scheduleDay = ScheduleDay.valueOf(
            appointmentDate.getDayOfWeek().name()
        );

        List<Schedule> schedules = scheduleRepository
            .findAllByEmployeeIdAndDayOfWeekAndStatus(
                employeeId,
                scheduleDay,
                ScheduleStatus.ACTIVE
            );

        if (schedules.isEmpty()) {
            throw new IllegalArgumentException(
                "El empleado no tiene horario disponible para ese día."
            );
        }

        boolean available = schedules.stream()
            .anyMatch(schedule ->
                !startTime.isBefore(schedule.getStartTime())
                    && !endTime.isAfter(schedule.getEndTime())
            );

        if (!available) {
            throw new IllegalArgumentException(
                "La cita está fuera del horario laboral del empleado."
            );
        }
    }

    /**
     * Comprueba que el empleado no tenga otra cita (no cancelada) que se cruce.
     *
     * @param appointmentId cita que se está editando, para no compararla
     *                      consigo misma; {@code null} al crear.
     */
    public void validateAppointmentOverlap(
        Long employeeId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        Long appointmentId
    ) {
        boolean overlap = appointmentRepository
            .findAllByEmployeeIdAndAppointmentDate(employeeId, appointmentDate)
            .stream()
            .filter(appointment ->
                appointmentId == null
                    || !appointment.getId().equals(appointmentId)
            )
            .filter(appointment ->
                appointment.getStatus() != AppointmentStatus.CANCELLED
            )
            .anyMatch(appointment ->
                startTime.isBefore(appointment.getEndTime())
                    && endTime.isAfter(appointment.getStartTime())
            );

        if (overlap) {
            throw new IllegalArgumentException(
                "El empleado ya tiene una cita en ese horario."
            );
        }
    }

    public void validateAppointmentCanBeModified(Appointment appointment) {
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException(
                "La cita no puede ser modificada en su estado actual."
            );
        }
    }

    public void validateStatus(
        Appointment appointment,
        AppointmentStatus... allowedStatuses
    ) {
        for (AppointmentStatus status : allowedStatuses) {
            if (appointment.getStatus() == status) {
                return;
            }
        }

        throw new IllegalArgumentException(
            "La cita no puede cambiar de estado desde "
                + appointment.getStatus()
                + "."
        );
    }
}
