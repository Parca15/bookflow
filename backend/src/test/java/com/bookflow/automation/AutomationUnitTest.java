package com.bookflow.automation;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.automation.event.AppointmentEntityListenerTestAccess;
import com.bookflow.automation.event.AppointmentEventType;
import com.bookflow.automation.security.ApiKeys;
import com.bookflow.automation.service.IntegrationApiServiceTestAccess;
import com.bookflow.automation.service.PhoneNumbers;
import com.bookflow.employee.entity.Employee;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AutomationUnitTest {

    @Test
    void normalizesPhonesForWhatsapp() {
        assertThat(PhoneNumbers.toWhatsapp("300 123 4567", "57")).isEqualTo("573001234567");
        assertThat(PhoneNumbers.toWhatsapp("+57 (300) 123-4567", "57")).isEqualTo("573001234567");
        assertThat(PhoneNumbers.toWhatsapp("0057 3001234567", "57")).isEqualTo("573001234567");
        assertThat(PhoneNumbers.toWhatsapp("+1 415 555 0100", "57")).isEqualTo("14155550100");
        assertThat(PhoneNumbers.toWhatsapp("  ", "57")).isNull();
        assertThat(PhoneNumbers.sameNumber("3001234567", "573001234567", "57")).isTrue();
        assertThat(PhoneNumbers.sameNumber("3001234567", "3001234568", "57")).isFalse();
    }

    @Test
    void apiKeysAreRandomAndHashed() {
        String a = ApiKeys.generate();
        String b = ApiKeys.generate();
        assertThat(a).startsWith(ApiKeys.PREFIX).isNotEqualTo(b);
        assertThat(ApiKeys.hash(a)).hasSize(64).isEqualTo(ApiKeys.hash(a)).isNotEqualTo(ApiKeys.hash(b));
        assertThat(ApiKeys.visiblePrefix(a)).hasSize(ApiKeys.VISIBLE_PREFIX_LENGTH);
    }

    @Test
    void detectsAppointmentChanges() {
        Appointment a = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        assertThat(AppointmentEntityListenerTestAccess.detect(a)).isNull();

        a.setStartTime(LocalTime.of(10, 0));
        assertThat(AppointmentEntityListenerTestAccess.detect(a)).isEqualTo(AppointmentEventType.RESCHEDULED);

        Appointment cancelled = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        cancelled.setStatus(AppointmentStatus.CANCELLED);
        assertThat(AppointmentEntityListenerTestAccess.detect(cancelled)).isEqualTo(AppointmentEventType.CANCELLED);

        Appointment completed = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        completed.setStatus(AppointmentStatus.COMPLETED);
        assertThat(AppointmentEntityListenerTestAccess.detect(completed)).isEqualTo(AppointmentEventType.COMPLETED);

        // Pasar la cita a otro profesional también es un cambio que se avisa.
        Appointment reassigned = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        Employee other = new Employee();
        other.setId(2L);
        reassigned.setEmployee(other);
        assertThat(AppointmentEntityListenerTestAccess.detect(reassigned)).isEqualTo(AppointmentEventType.RESCHEDULED);

        Appointment voided = appointment(AppointmentStatus.COMPLETED, LocalTime.of(9, 0));
        voided.setStatus(AppointmentStatus.CANCELLED);
        assertThat(AppointmentEntityListenerTestAccess.detect(voided)).isNull();

        // Marcar el recordatorio o aplicar un cupón no es un cambio notificable.
        Appointment reminder = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        reminder.setReminderSentAt(java.time.LocalDateTime.now());
        reminder.setNotes("otra nota");
        assertThat(AppointmentEntityListenerTestAccess.detect(reminder)).isNull();
    }

    @Test
    void slotsSkipBusyTimesAndRespectRange() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setName("Ana");

        Appointment busy = appointment(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0));
        busy.setEndTime(LocalTime.of(9, 30));

        var slots = IntegrationApiServiceTestAccess.slots(
            employee, LocalTime.of(8, 0), LocalTime.of(10, 30), 45, 30, LocalTime.MIN, List.of(busy)
        );

        assertThat(slots).extracting(s -> s.startTime().toString())
            // 08:30 se cruza con 09:00-09:30, 09:00 también; 10:00 terminaría 10:45 > 10:30.
            .containsExactly("08:00", "09:30");
        assertThat(slots).allSatisfy(s -> assertThat(s.employeeId()).isEqualTo(7L));
    }

    @Test
    void slotsRespectEarliestTimeAndMidnight() {
        Employee employee = new Employee();
        employee.setId(1L);
        employee.setName("Carlos");

        var slots = IntegrationApiServiceTestAccess.slots(
            employee, LocalTime.of(22, 0), LocalTime.of(23, 59), 60, 30, LocalTime.of(22, 15), List.of()
        );
        assertThat(slots).extracting(s -> s.startTime().toString()).containsExactly("22:30");
    }

    private static Appointment appointment(AppointmentStatus status, LocalTime start) {
        Appointment a = new Appointment();
        a.setStatus(status);
        a.setAppointmentDate(LocalDate.of(2030, 1, 15));
        a.setStartTime(start);
        a.setEndTime(start.plusMinutes(30));
        a.setLoadedStatus(status);
        a.setLoadedDate(a.getAppointmentDate());
        a.setLoadedStartTime(start);
        Employee employee = new Employee();
        employee.setId(1L);
        a.setEmployee(employee);
        a.setLoadedEmployeeId(1L);
        return a;
    }
}
