package com.bookflow.appointment.dto.response;

import com.bookflow.appointment.entity.AppointmentStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
public class AppointmentResponse {

    private Long id;

    private Long companyId;

    private Long clientId;

    private Long employeeId;

    private LocalDate appointmentDate;

    private LocalTime startTime;

    private LocalTime endTime;

    private AppointmentStatus status;

    private String notes;

    private List<AppointmentServiceResponse> services;

    private BigDecimal totalPrice;

    private Integer totalDurationMinutes;

    private Long promotionId;

    private String couponCode;

    private BigDecimal couponDiscountAmount;

    private LocalDateTime couponAppliedAt;

    /** Total pagado hasta ahora (0 si la cita está cancelada). */
    private BigDecimal totalPaid;

    /** Lo que falta por pagar: total con descuento menos lo pagado. */
    private BigDecimal balance;

    /** Abono que exigen los servicios de la cita (0 si ninguno lo exige). */
    private BigDecimal depositRequired;

    /** true si la cita está programada y lo pagado todavía no cubre el abono exigido. */
    private boolean depositPending;

    /** Si el abono no se paga antes de esta hora, la cita se cancela sola (null = no). */
    private LocalDateTime depositDueAt;
}
