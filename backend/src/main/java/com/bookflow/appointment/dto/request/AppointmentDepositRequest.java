package com.bookflow.appointment.dto.request;

import com.bookflow.payment.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** Abono que se registra en caja al momento de agendar la cita. */
@Data
public class AppointmentDepositRequest {

    @NotNull
    @DecimalMin(value = "0.01", message = "El valor del abono debe ser mayor que cero.")
    private BigDecimal amount;

    @NotNull
    private PaymentMethod paymentMethod;

    @Size(max = 500)
    private String notes;
}
