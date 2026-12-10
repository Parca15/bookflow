package com.bookflow.automation.repository;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Consultas de citas propias de la integración con n8n. Las actualizaciones masivas
 * (JPQL) no disparan los callbacks JPA, así que no generan eventos nuevos.
 */
public interface AutomationAppointmentRepository extends Repository<Appointment, Long> {

    @Query("""
        SELECT DISTINCT a FROM Appointment a
        JOIN FETCH a.company
        JOIN FETCH a.client
        JOIN FETCH a.employee
        LEFT JOIN FETCH a.services s
        LEFT JOIN FETCH s.catalog
        WHERE a.id = :id
        """)
    Optional<Appointment> findDetailedById(@Param("id") Long id);

    @Query("""
        SELECT a.id FROM Appointment a
        WHERE a.company.id IN :companyIds
          AND a.status = :status
          AND a.reminderSentAt IS NULL
          AND a.appointmentDate BETWEEN :from AND :to
        """)
    List<Long> findReminderCandidateIds(
        @Param("companyIds") List<Long> companyIds,
        @Param("status") AppointmentStatus status,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to
    );

    @Query("""
        SELECT a FROM Appointment a
        JOIN FETCH a.employee
        WHERE a.company.id = :companyId
          AND a.client.id = :clientId
          AND a.status = :status
          AND a.appointmentDate >= :from
        ORDER BY a.appointmentDate, a.startTime
        """)
    List<Appointment> findUpcomingByClient(
        @Param("companyId") Long companyId,
        @Param("clientId") Long clientId,
        @Param("status") AppointmentStatus status,
        @Param("from") LocalDate from
    );

    @Query("""
        SELECT DISTINCT a FROM Appointment a
        JOIN FETCH a.client
        LEFT JOIN FETCH a.services s
        LEFT JOIN FETCH s.catalog
        WHERE a.company.id = :companyId
          AND a.employee.id = :employeeId
          AND a.status = :status
          AND a.appointmentDate BETWEEN :from AND :to
        ORDER BY a.appointmentDate, a.startTime
        """)
    List<Appointment> findAgendaByEmployee(
        @Param("companyId") Long companyId,
        @Param("employeeId") Long employeeId,
        @Param("status") AppointmentStatus status,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to
    );

    @Modifying
    @Query("UPDATE Appointment a SET a.reminderSentAt = :sentAt WHERE a.id = :id")
    int markReminderSent(@Param("id") Long id, @Param("sentAt") LocalDateTime sentAt);

    @Modifying
    @Query("UPDATE Appointment a SET a.reminderSentAt = NULL WHERE a.id = :id")
    int clearReminder(@Param("id") Long id);
}
