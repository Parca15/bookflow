package com.bookflow.payment.service.impl;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.support.AppointmentTiming;
import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.cash.repository.CashRegisterRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.payment.dto.request.CreatePaymentRequest;
import com.bookflow.payment.dto.response.PaymentResponse;
import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.mapper.PaymentMapper;
import com.bookflow.payment.repository.PaymentRepository;
import com.bookflow.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PaymentServiceImpl
    implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final AppointmentRepository appointmentRepository;
    private final CashRegisterRepository cashRegisterRepository;

    @Override
    public PaymentResponse create(
        Long companyId,
        Long appointmentId,
        CreatePaymentRequest request
    ) {

        Appointment appointment =
            findAppointment(companyId, appointmentId);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException(
                "No se pueden registrar pagos en una cita cancelada."
            );
        }

        CashRegister cashRegister =
            cashRegisterRepository
                .findByCompanyIdAndStatus(
                    companyId,
                    CashRegisterStatus.OPEN
                )
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "La empresa no tiene una caja abierta."
                    )
                );

        BigDecimal totalAppointment =
            appointment.getServices()
                .stream()
                .map(item -> item.getPrice())
                .reduce(
                    BigDecimal.ZERO,
                    BigDecimal::add
                );

        BigDecimal couponDiscount =
            appointment.getCouponDiscountAmount() != null
                ? appointment.getCouponDiscountAmount()
                : BigDecimal.ZERO;

        BigDecimal totalAfterCoupon =
            totalAppointment.subtract(couponDiscount);

        if (totalAfterCoupon.compareTo(BigDecimal.ZERO) < 0) {
            totalAfterCoupon = BigDecimal.ZERO;
        }

        BigDecimal totalPaid =
            paymentRepository
                .calculateTotalByAppointmentId(
                    appointmentId
                );

        BigDecimal newTotal =
            totalPaid.add(request.getAmount());

        if (newTotal.compareTo(totalAfterCoupon) > 0) {

            throw new IllegalArgumentException(
                "El abono supera el saldo pendiente de la cita."
            );
        }

        Payment payment = new Payment();

        payment.setAppointment(
            appointment
        );

        payment.setCashRegister(
            cashRegister
        );

        payment.setAmount(
            request.getAmount()
        );

        payment.setPaymentDate(
            LocalDateTime.now()
        );

        payment.setPaymentMethod(
            request.getPaymentMethod()
        );

        payment.setNotes(
            request.getNotes()
        );

        payment =
            paymentRepository.save(payment);

        // Pagada por completo y con la hora de inicio ya cumplida: la cita queda
        // completada sin tener que pulsar "Completar". Si se paga por adelantado,
        // sigue programada (y recibe sus recordatorios) hasta su hora.
        if (
            appointment.getStatus() == AppointmentStatus.SCHEDULED
                && newTotal.compareTo(totalAfterCoupon) >= 0
                && AppointmentTiming.hasStarted(appointment, LocalDateTime.now())
        ) {
            appointment.setStatus(AppointmentStatus.COMPLETED);
        }

        return paymentMapper.toResponse(payment);
    }

    @Override
    public PaymentResponse voidPayment(
        Long companyId,
        Long paymentId,
        String reason,
        String voidedBy
    ) {

        Payment payment = paymentRepository
            .findByIdAndAppointmentCompanyId(paymentId, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el pago con id: " + paymentId
                )
            );

        if (payment.isVoided()) {
            throw new IllegalArgumentException("Ese pago ya está anulado.");
        }

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Escribe el motivo de la anulación.");
        }

        // Solo con la caja de ese pago abierta: una caja cerrada ya cuadró su dinero.
        // Para devolver dinero de días anteriores se registra un gasto.
        CashRegister cashRegister = payment.getCashRegister();
        if (cashRegister == null || cashRegister.getStatus() != CashRegisterStatus.OPEN) {
            throw new IllegalArgumentException(
                "La caja de ese pago ya se cerró. Para devolver ese dinero registra un gasto."
            );
        }

        payment.setVoidedAt(LocalDateTime.now());
        payment.setVoidedBy(voidedBy);
        payment.setVoidReason(reason.trim());
        payment = paymentRepository.save(payment);

        // Si la cita estaba completada y ahora queda saldo, vuelve a programada:
        // se puede cobrar de nuevo o, si ya no tiene pagos, cancelar.
        Appointment appointment = payment.getAppointment();
        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            BigDecimal paid = paymentRepository.calculateTotalByAppointmentId(appointment.getId());
            if (paid == null || paid.compareTo(totalAfterCoupon(appointment)) < 0) {
                appointment.setStatus(AppointmentStatus.SCHEDULED);
            }
        }

        return paymentMapper.toResponse(payment);
    }

    private static BigDecimal totalAfterCoupon(Appointment appointment) {
        BigDecimal total = appointment.getServices().stream()
            .map(item -> item.getPrice())
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = appointment.getCouponDiscountAmount() != null
            ? appointment.getCouponDiscountAmount()
            : BigDecimal.ZERO;
        BigDecimal result = total.subtract(discount);
        return result.signum() < 0 ? BigDecimal.ZERO : result;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse findById(
        Long companyId,
        Long paymentId
    ) {

        Payment payment = paymentRepository
            .findByIdAndAppointmentCompanyId(
                paymentId,
                companyId
            )
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el abono con id: "
                        + paymentId
                )
            );

        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> findAllByAppointment(
        Long companyId,
        Long appointmentId
    ) {

        findAppointment(companyId, appointmentId);

        return paymentRepository
            .findAllByAppointmentId(appointmentId)
            .stream()
            .map(paymentMapper::toResponse)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal calculateTotalPaid(
        Long companyId,
        Long appointmentId
    ) {

        findAppointment(companyId, appointmentId);

        return paymentRepository
            .calculateTotalByAppointmentId(
                appointmentId
            );
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal calculateBalance(
        Long companyId,
        Long appointmentId
    ) {

        Appointment appointment =
            findAppointment(companyId, appointmentId);

        BigDecimal totalAppointment =
            appointment.getServices()
                .stream()
                .map(item -> item.getPrice())
                .reduce(
                    BigDecimal.ZERO,
                    BigDecimal::add
                );

        BigDecimal couponDiscount =
            appointment.getCouponDiscountAmount() != null
                ? appointment.getCouponDiscountAmount()
                : BigDecimal.ZERO;

        BigDecimal totalWithDiscount =
            totalAppointment.subtract(couponDiscount);

        if (totalWithDiscount.compareTo(BigDecimal.ZERO) < 0) {
            totalWithDiscount = BigDecimal.ZERO;
        }

        BigDecimal totalPaid =
            paymentRepository
                .calculateTotalByAppointmentId(
                    appointmentId
                );

        return totalWithDiscount.subtract(totalPaid);
    }

    private Appointment findAppointment(
        Long companyId,
        Long appointmentId
    ) {

        return appointmentRepository
            .findByIdAndCompanyId(
                appointmentId,
                companyId
            )
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la cita con id: "
                        + appointmentId
                )
            );
    }
}
