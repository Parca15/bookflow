package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.appointment.service.support.AppointmentResponseBuilder;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.whatsapp.SelfServiceCancellations;
import com.bookflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Cancela las citas agendadas por WhatsApp cuyo abono no se registró antes del plazo
 * (deposit_due_at, calculado con las horas que configuró el negocio) y libera el horario.
 * El cliente recibe un aviso explicando el motivo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UnpaidDepositCanceller {

    private final AppointmentRepository appointmentRepository;
    private final PaymentRepository paymentRepository;
    private final AppointmentService appointmentService;
    private final SelfServiceCancellations cancellations;
    private final AutomationProperties properties;
    private final TransactionTemplate transactionTemplate;

    @Scheduled(
        initialDelayString = "${automation.deposit-initial-delay-ms:90000}",
        fixedDelayString = "${automation.deposit-check-interval-ms:300000}"
    )
    public void cancelExpired() {
        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        List<Appointment> due = appointmentRepository
            .findAllByStatusAndDepositDueAtLessThanEqual(AppointmentStatus.SCHEDULED, now);

        for (Appointment candidate : due) {
            Long id = candidate.getId();
            try {
                transactionTemplate.executeWithoutResult(status -> process(id, now));
            } catch (RuntimeException e) {
                log.warn("Abonos vencidos: no se pudo revisar la cita {}: {}", id, e.getMessage());
            }
        }
    }

    /** @return true si la cita se canceló. */
    boolean process(Long appointmentId, LocalDateTime now) {
        Appointment appointment = appointmentRepository.findById(appointmentId).orElse(null);
        if (appointment == null
            || appointment.getStatus() != AppointmentStatus.SCHEDULED
            || appointment.getDepositDueAt() == null
            || appointment.getDepositDueAt().isAfter(now)) {
            return false;
        }

        // Ya no se vuelve a revisar: o se pagó, o se cancela ahora.
        appointment.setDepositDueAt(null);

        BigDecimal required = AppointmentResponseBuilder.calculateRequiredDeposit(appointment);
        BigDecimal paid = paymentRepository.calculateTotalByAppointmentId(appointmentId);
        if (paid != null && paid.compareTo(required) >= 0) {
            return false;
        }
        // Pagó una parte del abono: con dinero recibido la cita ya no se cancela.
        if (paid != null && paid.signum() > 0) {
            log.info("Cita {}: abono incompleto pero con dinero recibido, no se cancela", appointmentId);
            return false;
        }

        cancellations.markUnpaidDeposit(appointmentId);
        appointmentService.cancel(appointment.getCompany().getId(), appointmentId);
        log.info("Cita {} cancelada: no se pagó el abono a tiempo", appointmentId);
        return true;
    }
}
