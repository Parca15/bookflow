package com.bookflow.appointment.repository;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository
    extends JpaRepository<Appointment, Long> {

    Optional<Appointment> findByIdAndCompanyId(
        Long id,
        Long companyId
    );

    List<Appointment> findAllByEmployeeIdAndAppointmentDate(
        Long employeeId,
        LocalDate appointmentDate
    );

    List<Appointment> findAllByClientId(
        Long clientId
    );

    List<Appointment> findAllByCompanyIdAndAppointmentDate(
        Long companyId,
        LocalDate appointmentDate
    );

    List<Appointment> findAllByCompanyIdOrderByIdDesc(
        Long companyId
    );

    List<Appointment> findAllByCompanyIdAndStatus(
        Long companyId,
        AppointmentStatus status
    );

    boolean existsByEmployeeIdAndAppointmentDateAndStartTimeLessThanAndEndTimeGreaterThan(
        Long employeeId,
        LocalDate appointmentDate,
        LocalTime endTime,
        LocalTime startTime
    );

    List<Appointment> findAllByCompanyIdAndAppointmentDateBetween(
        Long companyId,
        LocalDate startDate,
        LocalDate endDate
    );

    List<Appointment> findAllByCompanyIdAndAppointmentDateBetweenOrderByAppointmentDateAscStartTimeAsc(
        Long companyId,
        LocalDate startDate,
        LocalDate endDate
    );

    /** Citas por día y estado en un rango, sin cargar las citas: [fecha, estado, cantidad]. */
    @Query("""
        SELECT a.appointmentDate, a.status, COUNT(a)
        FROM Appointment a
        WHERE a.company.id = :companyId
        AND a.appointmentDate BETWEEN :startDate AND :endDate
        GROUP BY a.appointmentDate, a.status
    """)
    List<Object[]> countByDateAndStatus(
        @Param("companyId") Long companyId,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );
}
