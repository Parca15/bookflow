package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.whatsapp.SelfServiceCancellations;
import com.bookflow.company.entity.Company;
import com.bookflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UnpaidDepositCancellerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 16, 0);

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AppointmentService appointmentService;

    private final SelfServiceCancellations cancellations = new SelfServiceCancellations();
    private UnpaidDepositCanceller canceller;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        canceller = new UnpaidDepositCanceller(appointmentRepository, paymentRepository,
            appointmentService, cancellations, new AutomationProperties(), null);

        Company company = new Company();
        company.setId(1L);
        appointment = new Appointment();
        appointment.setId(50L);
        appointment.setCompany(company);
        appointment.setStatus(AppointmentStatus.SCHEDULED);
        appointment.setDepositDueAt(NOW.minusMinutes(1));
        AppointmentItem item = new AppointmentItem();
        item.setPrice(new BigDecimal("80000"));
        item.setDepositAmount(new BigDecimal("30000"));
        appointment.getServices().add(item);

        when(appointmentRepository.findById(50L)).thenReturn(Optional.of(appointment));
    }

    @Test
    void cancelsWhenDepositNotPaidInTime() {
        when(paymentRepository.calculateTotalByAppointmentId(50L)).thenReturn(BigDecimal.ZERO);

        assertThat(canceller.process(50L, NOW)).isTrue();

        verify(appointmentService).cancel(1L, 50L);
        assertThat(appointment.getDepositDueAt()).isNull();
        assertThat(cancellations.consumeUnpaidDeposit(50L)).isTrue();
    }

    @Test
    void keepsAppointmentWhenPartOfTheDepositWasPaid() {
        when(paymentRepository.calculateTotalByAppointmentId(50L)).thenReturn(new BigDecimal("10000"));

        assertThat(canceller.process(50L, NOW)).isFalse();

        verify(appointmentService, never()).cancel(anyLong(), anyLong());
        assertThat(appointment.getDepositDueAt()).isNull();
    }

    @Test
    void keepsAppointmentWhenDepositWasPaid() {
        when(paymentRepository.calculateTotalByAppointmentId(50L)).thenReturn(new BigDecimal("30000"));

        assertThat(canceller.process(50L, NOW)).isFalse();

        verify(appointmentService, never()).cancel(anyLong(), anyLong());
        assertThat(appointment.getDepositDueAt()).isNull();
    }

    @Test
    void waitsUntilTheDeadline() {
        appointment.setDepositDueAt(NOW.plusMinutes(30));

        assertThat(canceller.process(50L, NOW)).isFalse();

        verify(appointmentService, never()).cancel(anyLong(), anyLong());
        assertThat(appointment.getDepositDueAt()).isNotNull();
    }

    @Test
    void ignoresAppointmentsNoLongerScheduled() {
        appointment.setStatus(AppointmentStatus.COMPLETED);

        assertThat(canceller.process(50L, NOW)).isFalse();

        verify(appointmentService, never()).cancel(anyLong(), anyLong());
    }
}
