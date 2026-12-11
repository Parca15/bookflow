package com.bookflow.report.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.cash.repository.CashRegisterRepository;
import com.bookflow.client.entity.Client;
import com.bookflow.client.entity.ClientStatus;
import com.bookflow.expense.entity.Expense;
import com.bookflow.expense.repository.ExpenseRepository;
import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.entity.PaymentMethod;
import com.bookflow.payment.repository.PaymentRepository;
import com.bookflow.report.dto.response.DashboardSummaryResponse;
import com.bookflow.report.service.impl.ReportServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private CashRegisterRepository cashRegisterRepository;
    @Mock private com.bookflow.client.repository.ClientRepository clientRepository;
    @InjectMocks private ReportServiceImpl reportService;

    private Appointment appointment;
    private Payment payment;
    private Client client;

    @BeforeEach
    void setUp() {
        Client clientEntity = new Client();
        clientEntity.setId(10L);
        clientEntity.setFirstName("Juan");
        clientEntity.setLastName("Pérez");

        appointment = new Appointment();
        appointment.setId(1L);
        appointment.setClient(clientEntity);
        appointment.setAppointmentDate(LocalDate.now());
        appointment.setStartTime(LocalTime.of(10, 0));
        appointment.setEndTime(LocalTime.of(11, 0));
        appointment.setStatus(AppointmentStatus.COMPLETED);

        payment = new Payment();
        payment.setId(1L);
        payment.setAppointment(appointment);
        payment.setAmount(new BigDecimal("50000"));
        payment.setPaymentMethod(PaymentMethod.CASH);
        payment.setPaymentDate(LocalDate.now().atTime(10, 30));

        client = new Client();
        client.setId(10L);
        client.setFirstName("Juan");
        client.setLastName("Pérez");
        client.setStatus(ClientStatus.ACTIVE);
    }

    @Test
    void getDashboardSummary_returnsData() {
        when(appointmentRepository.findAllByCompanyIdAndAppointmentDate(eq(1L), any(LocalDate.class)))
            .thenReturn(List.of(appointment));
        when(appointmentRepository.countByDateAndStatus(eq(1L), any(LocalDate.class), any(LocalDate.class)))
            .thenReturn(List.<Object[]>of(
                new Object[] { LocalDate.now(), AppointmentStatus.COMPLETED, 3L },
                new Object[] { LocalDate.now(), AppointmentStatus.CANCELLED, 1L }
            ));
        when(paymentRepository.findAllByCompanyIdAndPaymentDateBetween(eq(1L), any(), any())).thenReturn(List.of(payment));
        when(expenseRepository.findAllByCompanyIdAndExpenseDateBetween(eq(1L), any(), any())).thenReturn(List.of());
        when(cashRegisterRepository.findByCompanyIdAndStatus(1L, CashRegisterStatus.OPEN)).thenReturn(Optional.empty());

        DashboardSummaryResponse result = reportService.getDashboardSummary(1L);

        assertNotNull(result);
        assertEquals(1L, result.getCompanyId());
        assertEquals(1, result.getTodayAppointments());
        assertEquals(new BigDecimal("50000"), result.getTodayPayments());
        assertEquals("Juan Pérez", result.getTodayAppointmentsList().get(0).getClientName());
        assertEquals(4, result.getMonthlyTotalAppointments());
        assertEquals(3, result.getMonthlyCompletedAppointments());
        assertEquals(1, result.getMonthlyCancelledAppointments());
        assertEquals(4, result.getAppointmentCountsByDate().get(LocalDate.now().toString()));
    }

    @Test
    void getMonthlyReport_dailyBreakdownUsesExpensesNotPayments() {
        LocalDate day = LocalDate.of(2026, 3, 10);
        appointment.setAppointmentDate(day);
        payment.setPaymentDate(day.atTime(10, 30));

        Expense expense = new Expense();
        expense.setAmount(new BigDecimal("12000"));
        expense.setPaymentMethod(PaymentMethod.CASH);
        expense.setExpenseDate(day.atTime(15, 0));

        when(appointmentRepository.findAllByCompanyIdAndAppointmentDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
            .thenReturn(List.of(appointment));
        when(paymentRepository.findAllByCompanyIdAndPaymentDateBetween(eq(1L), any(), any())).thenReturn(List.of(payment));
        when(expenseRepository.findAllByCompanyIdAndExpenseDateBetween(eq(1L), any(), any())).thenReturn(List.of(expense));

        var result = reportService.getMonthlyReport(1L, 2026, 3);
        var tenth = result.getDailyBreakdown().get(9);

        assertEquals(10, tenth.getDay());
        assertEquals(new BigDecimal("50000"), tenth.getPayments());
        assertEquals(new BigDecimal("12000"), tenth.getExpenses());
    }

    @Test
    void getMonthlyReport_dailyBreakdownAddsUpToMonthlyIncome() {
        // Un pago de una cita cancelada no llega en la lista del mes (la consulta lo excluye),
        // así que tampoco debe aparecer en el desglose diario.
        LocalDate day = LocalDate.of(2026, 3, 10);
        appointment.setAppointmentDate(day);
        payment.setPaymentDate(day.atTime(10, 30));
        Appointment cancelled = new Appointment();
        cancelled.setId(2L);
        cancelled.setAppointmentDate(day);
        cancelled.setStatus(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findAllByCompanyIdAndAppointmentDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
            .thenReturn(List.of(appointment, cancelled));
        when(paymentRepository.findAllByCompanyIdAndPaymentDateBetween(eq(1L), any(), any())).thenReturn(List.of(payment));
        when(expenseRepository.findAllByCompanyIdAndExpenseDateBetween(eq(1L), any(), any())).thenReturn(List.of());

        var result = reportService.getMonthlyReport(1L, 2026, 3);
        BigDecimal breakdownTotal = result.getDailyBreakdown().stream()
            .map(d -> d.getPayments()).reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(new BigDecimal("50000"), result.getDailyBreakdown().get(9).getPayments());
        assertEquals(0, breakdownTotal.compareTo(result.getTotalPayments()));
    }

    @Test
    void getDashboardSummary_withCashRegister() {
        CashRegister cashRegister = new CashRegister();
        cashRegister.setId(5L);
        cashRegister.setStatus(CashRegisterStatus.OPEN);
        cashRegister.setOpeningAmount(new BigDecimal("200000"));

        when(appointmentRepository.findAllByCompanyIdAndAppointmentDate(eq(1L), any(LocalDate.class)))
            .thenReturn(List.of());
        when(appointmentRepository.countByDateAndStatus(eq(1L), any(LocalDate.class), any(LocalDate.class)))
            .thenReturn(List.of());
        when(expenseRepository.findAllByCompanyIdAndExpenseDateBetween(eq(1L), any(), any())).thenReturn(List.of());
        when(cashRegisterRepository.findByCompanyIdAndStatus(1L, CashRegisterStatus.OPEN))
            .thenReturn(Optional.of(cashRegister));

        DashboardSummaryResponse result = reportService.getDashboardSummary(1L);

        assertNotNull(result.getCashRegister());
        assertEquals(5L, result.getCashRegister().getId());
        assertEquals(new BigDecimal("200000"), result.getCashRegister().getOpeningAmount());
    }
}
