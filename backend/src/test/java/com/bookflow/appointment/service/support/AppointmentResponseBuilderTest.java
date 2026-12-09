package com.bookflow.appointment.service.support;

import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.mapper.AppointmentMapper;
import com.bookflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentResponseBuilderTest {

    @Mock private AppointmentMapper appointmentMapper;
    @Mock private PaymentRepository paymentRepository;

    private Appointment appointment(long id, String price, String discount) {
        Appointment appointment = new Appointment();
        appointment.setId(id);
        appointment.setCouponDiscountAmount(discount != null ? new BigDecimal(discount) : null);
        AppointmentItem item = new AppointmentItem();
        item.setPrice(new BigDecimal(price));
        item.setDurationMinutes(30);
        appointment.getServices().add(item);
        return appointment;
    }

    @Test
    void buildAll_fillsPaidAndBalanceWithASingleQuery() {
        when(appointmentMapper.toResponse(any(Appointment.class)))
            .thenAnswer(inv -> new AppointmentResponse());
        when(paymentRepository.sumAmountsByAppointmentIds(List.of(1L, 2L, 3L)))
            .thenReturn(List.<Object[]>of(
                new Object[] { 1L, new BigDecimal("50000") },
                new Object[] { 3L, new BigDecimal("10000") }
            ));

        AppointmentResponseBuilder builder = new AppointmentResponseBuilder(appointmentMapper, paymentRepository);
        List<AppointmentResponse> result = builder.buildAll(List.of(
            appointment(1L, "50000", null),        // pagada
            appointment(2L, "40000", "5000"),      // sin pagos, con cupón
            appointment(3L, "20000", "30000")      // cupón mayor al total: el total queda en 0, no negativo
        ));

        assertEquals(new BigDecimal("50000"), result.get(0).getTotalPaid());
        assertEquals(0, result.get(0).getBalance().signum());
        assertEquals(BigDecimal.ZERO, result.get(1).getTotalPaid());
        assertEquals(new BigDecimal("35000"), result.get(1).getBalance());
        assertEquals(new BigDecimal("-10000"), result.get(2).getBalance());
        assertEquals(30, result.get(0).getTotalDurationMinutes());
        verify(paymentRepository, times(1)).sumAmountsByAppointmentIds(any());
    }

    @Test
    void buildAll_emptyListDoesNotQuery() {
        AppointmentResponseBuilder builder = new AppointmentResponseBuilder(appointmentMapper, paymentRepository);
        assertTrue(builder.buildAll(List.of()).isEmpty());
        verify(paymentRepository, never()).sumAmountsByAppointmentIds(any());
    }
}
