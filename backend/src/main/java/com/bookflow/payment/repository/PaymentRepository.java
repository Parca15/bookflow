package com.bookflow.payment.repository;

import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.entity.PaymentMethod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
public interface PaymentRepository
    extends JpaRepository<Payment, Long> {

    Optional<Payment> findByIdAndAppointmentCompanyId(
        Long id,
        Long companyId
    );

    List<Payment> findAllByAppointmentId(
        Long appointmentId
    );

    List<Payment> findAllByAppointmentIdIn(
        List<Long> appointmentIds
    );

    @Query("""
        SELECT COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.appointment.id = :appointmentId
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
    """)
    BigDecimal calculateTotalByAppointmentId(
        @Param("appointmentId") Long appointmentId
    );

    /**
     * Total pagado por cada cita de la lista, en una sola consulta.
     * Igual que {@link #calculateTotalByAppointmentId}: las citas canceladas no suman.
     * Cada fila es [appointmentId (Long), total (BigDecimal)].
     */
    @Query("""
        SELECT p.appointment.id, COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.appointment.id IN :appointmentIds
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
        GROUP BY p.appointment.id
    """)
    List<Object[]> sumAmountsByAppointmentIds(
        @Param("appointmentIds") Collection<Long> appointmentIds
    );

    List<Payment> findAllByCashRegisterId(
        Long cashRegisterId
    );

    @Query("""
        SELECT p FROM Payment p
        WHERE p.appointment.company.id = :companyId
        AND p.paymentDate >= :start
        AND p.paymentDate < :end
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
    """)
    List<Payment> findAllByCompanyIdAndPaymentDateBetween(
        @Param("companyId") Long companyId,
        @Param("start") java.time.LocalDateTime start,
        @Param("end") java.time.LocalDateTime end
    );

    @Query("""
        SELECT COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.cashRegister.id = :cashRegisterId
        AND p.paymentMethod = :paymentMethod
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
    """)
    BigDecimal sumAmountByCashRegisterAndMethod(
        @Param("cashRegisterId") Long cashRegisterId,
        @Param("paymentMethod") PaymentMethod paymentMethod
    );

    @Query("""
        SELECT COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.cashRegister.id = :cashRegisterId
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
    """)
    BigDecimal sumAmountByCashRegister(
        @Param("cashRegisterId") Long cashRegisterId
    );

    @Query("""
        SELECT p.paymentMethod, COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.cashRegister.id = :cashRegisterId
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
        GROUP BY p.paymentMethod
    """)
    List<Object[]> sumAmountsByMethodForCashRegister(
        @Param("cashRegisterId") Long cashRegisterId
    );

    /** Igual que {@link #sumAmountsByMethodForCashRegister} pero para varias cajas: [cashRegisterId, método, total]. */
    @Query("""
        SELECT p.cashRegister.id, p.paymentMethod, COALESCE(SUM(p.amount), 0)
        FROM Payment p
        WHERE p.cashRegister.id IN :cashRegisterIds
        AND p.appointment.status <> com.bookflow.appointment.entity.AppointmentStatus.CANCELLED
        AND p.voidedAt IS NULL
        GROUP BY p.cashRegister.id, p.paymentMethod
    """)
    List<Object[]> sumAmountsByMethodForCashRegisters(
        @Param("cashRegisterIds") Collection<Long> cashRegisterIds
    );

    List<Payment> findAllByCashRegisterIdIn(
        Collection<Long> cashRegisterIds
    );
}