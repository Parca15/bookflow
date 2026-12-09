package com.bookflow.appointment.service.support;

import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.mapper.AppointmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Arma la respuesta de una cita con sus totales de precio y duración.
 */
@Component
@RequiredArgsConstructor
public class AppointmentResponseBuilder {

    private final AppointmentMapper appointmentMapper;

    public AppointmentResponse build(Appointment appointment) {
        AppointmentResponse response = appointmentMapper.toResponse(appointment);

        int totalDuration = appointment.getServices()
            .stream()
            .mapToInt(AppointmentItem::getDurationMinutes)
            .sum();

        response.setTotalPrice(calculateSubtotal(appointment));
        response.setTotalDurationMinutes(totalDuration);

        return response;
    }

    /** Suma de los precios de los servicios, sin descuentos. */
    public static BigDecimal calculateSubtotal(Appointment appointment) {
        return appointment.getServices()
            .stream()
            .map(AppointmentItem::getPrice)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
