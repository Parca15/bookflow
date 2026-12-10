package com.bookflow.appointment.service.support;

import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.mapper.AppointmentMapper;
import com.bookflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Arma la respuesta de una cita con sus totales de precio, duración, lo pagado
 * y el saldo pendiente.
 */
@Component
@RequiredArgsConstructor
public class AppointmentResponseBuilder {

    private final AppointmentMapper appointmentMapper;
    private final PaymentRepository paymentRepository;

    public AppointmentResponse build(Appointment appointment) {
        return buildAll(List.of(appointment)).get(0);
    }

    /**
     * Arma varias respuestas con una sola consulta de pagos para todas las citas,
     * así el frontend no tiene que pedir el saldo de cada cita por separado.
     */
    public List<AppointmentResponse> buildAll(List<Appointment> appointments) {
        if (appointments.isEmpty()) {
            return List.of();
        }

        Map<Long, BigDecimal> paidByAppointment = totalsPaid(appointments);

        return appointments.stream()
            .map(appointment -> toResponse(
                appointment,
                paidByAppointment.getOrDefault(appointment.getId(), BigDecimal.ZERO)
            ))
            .toList();
    }

    private AppointmentResponse toResponse(Appointment appointment, BigDecimal totalPaid) {
        AppointmentResponse response = appointmentMapper.toResponse(appointment);

        int totalDuration = appointment.getServices()
            .stream()
            .mapToInt(AppointmentItem::getDurationMinutes)
            .sum();

        BigDecimal subtotal = calculateSubtotal(appointment);

        response.setTotalPrice(subtotal);
        response.setTotalDurationMinutes(totalDuration);
        response.setTotalPaid(totalPaid);
        response.setBalance(calculateTotalWithDiscount(appointment, subtotal).subtract(totalPaid));

        BigDecimal deposit = calculateRequiredDeposit(appointment);
        response.setDepositRequired(deposit);
        response.setDepositPending(
            appointment.getStatus() == AppointmentStatus.SCHEDULED
                && deposit.signum() > 0
                && totalPaid.compareTo(deposit) < 0
        );

        return response;
    }

    private Map<Long, BigDecimal> totalsPaid(List<Appointment> appointments) {
        List<Long> ids = appointments.stream()
            .map(Appointment::getId)
            .filter(id -> id != null)
            .toList();

        Map<Long, BigDecimal> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }

        List<Object[]> rows = paymentRepository.sumAmountsByAppointmentIds(ids);
        if (rows != null) {
            for (Object[] row : rows) {
                result.put((Long) row[0], row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO);
            }
        }
        return result;
    }

    /** Suma de los precios de los servicios, sin descuentos. */
    public static BigDecimal calculateSubtotal(Appointment appointment) {
        return appointment.getServices()
            .stream()
            .map(AppointmentItem::getPrice)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Suma de los abonos que exigen los servicios de la cita (0 si ninguno exige). */
    public static BigDecimal calculateRequiredDeposit(Appointment appointment) {
        return appointment.getServices()
            .stream()
            .map(AppointmentItem::getDepositAmount)
            .filter(amount -> amount != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Subtotal menos el descuento del cupón, nunca negativo (igual que el saldo de pagos). */
    private static BigDecimal calculateTotalWithDiscount(Appointment appointment, BigDecimal subtotal) {
        BigDecimal discount = appointment.getCouponDiscountAmount() != null
            ? appointment.getCouponDiscountAmount()
            : BigDecimal.ZERO;
        BigDecimal total = subtotal.subtract(discount);
        return total.signum() < 0 ? BigDecimal.ZERO : total;
    }
}
