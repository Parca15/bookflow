package com.bookflow.appointment.repository;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.Collection;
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

    /**
     * Citas para la pantalla de Pagos, paginadas y de la más reciente a la más antigua.
     * Con {@code onlyWithBalance} solo devuelve las que aún deben algo: total de servicios
     * menos el cupón mayor que lo pagado.
     */
    @Query(
        value = """
            SELECT a FROM Appointment a
            WHERE a.company.id = :companyId
            AND a.status IN :statuses
            AND (:onlyWithBalance = false OR
                COALESCE((SELECT SUM(i.price) FROM AppointmentItem i WHERE i.appointment = a), 0)
                    - COALESCE(a.couponDiscountAmount, 0)
                > COALESCE((SELECT SUM(p.amount) FROM Payment p WHERE p.appointment = a AND p.voidedAt IS NULL), 0))
            ORDER BY a.appointmentDate DESC, a.startTime DESC, a.id DESC
        """,
        countQuery = """
            SELECT COUNT(a) FROM Appointment a
            WHERE a.company.id = :companyId
            AND a.status IN :statuses
            AND (:onlyWithBalance = false OR
                COALESCE((SELECT SUM(i.price) FROM AppointmentItem i WHERE i.appointment = a), 0)
                    - COALESCE(a.couponDiscountAmount, 0)
                > COALESCE((SELECT SUM(p.amount) FROM Payment p WHERE p.appointment = a AND p.voidedAt IS NULL), 0))
        """
    )
    Page<Appointment> findPageForPayments(
        @Param("companyId") Long companyId,
        @Param("statuses") Collection<AppointmentStatus> statuses,
        @Param("onlyWithBalance") boolean onlyWithBalance,
        Pageable pageable
    );

    /** Citas cuyo plazo para pagar el abono ya venció (las revisa UnpaidDepositCanceller). */
    List<Appointment> findAllByStatusAndDepositDueAtLessThanEqual(
        AppointmentStatus status,
        java.time.LocalDateTime now
    );
}
