package com.bookflow.report.service.impl;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.expense.entity.Expense;
import com.bookflow.expense.repository.ExpenseRepository;
import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.entity.PaymentMethod;
import com.bookflow.payment.repository.PaymentRepository;
import com.bookflow.report.dto.response.DailyReportResponse;
import com.bookflow.report.dto.response.DashboardSummaryResponse;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.report.dto.response.MonthlyReportResponse;
import com.bookflow.report.service.ReportService;
import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.cash.repository.CashRegisterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private final AppointmentRepository appointmentRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final CashRegisterRepository cashRegisterRepository;
    private final ClientRepository clientRepository;

    @Override
    public DailyReportResponse getDailyReport(Long companyId, LocalDate date) {
        List<Appointment> appointments = appointmentRepository
            .findAllByCompanyIdAndAppointmentDate(companyId, date);
        List<Payment> allPayments = paymentRepository
            .findAllByCompanyIdAndPaymentDateBetween(
                companyId,
                date.atStartOfDay(),
                date.plusDays(1).atStartOfDay().minusNanos(1)
            );
        List<Expense> allExpenses = expenseRepository
            .findAllByCompanyIdAndExpenseDateBetween(
                companyId,
                date.atStartOfDay(),
                date.plusDays(1).atStartOfDay().minusNanos(1)
            );

        DailyReportResponse response = new DailyReportResponse();
        response.setCompanyId(companyId);
        response.setReportDate(date);

        fillAppointmentStats(response, appointments);
        fillPaymentStats(response, allPayments);
        fillExpenseStats(response, allExpenses);
        calculateNetResult(response);
        fillTopServices(response, appointments);

        return response;
    }

    @Override
    public MonthlyReportResponse getMonthlyReport(Long companyId, int year, int month) {
        LocalDate startDate = LocalDate.of(year, month, 1);
        LocalDate endDate = YearMonth.of(year, month).atEndOfMonth();

        List<Appointment> appointments = appointmentRepository
            .findAllByCompanyIdAndAppointmentDateBetween(companyId, startDate, endDate);
        List<Payment> allPayments = paymentRepository
            .findAllByCompanyIdAndPaymentDateBetween(
                companyId,
                startDate.atStartOfDay(),
                endDate.plusDays(1).atStartOfDay().minusNanos(1)
            );
        List<Expense> allExpenses = expenseRepository
            .findAllByCompanyIdAndExpenseDateBetween(
                companyId,
                startDate.atStartOfDay(),
                endDate.plusDays(1).atStartOfDay().minusNanos(1)
            );

        MonthlyReportResponse response = new MonthlyReportResponse();
        response.setCompanyId(companyId);
        response.setYear(year);
        response.setMonth(month);

        fillAppointmentStats(response, appointments);
        fillPaymentStats(response, allPayments);
        fillExpenseStats(response, allExpenses);
        calculateNetResult(response);
        fillDailyBreakdown(response, startDate, endDate, appointments, allPayments, allExpenses);
        fillTopServicesMonthly(response, appointments);
        response.setNewClients((int) clientRepository.countCreatedBetween(
            companyId,
            startDate.atStartOfDay(),
            endDate.plusDays(1).atStartOfDay()
        ));

        return response;
    }

    // ─── Shared helpers ───────────────────────────────────────

    private void fillAppointmentStats(DailyReportResponse r, List<Appointment> a) {
        r.setTotalAppointments(a.size());
        r.setCompletedAppointments(countByStatus(a, AppointmentStatus.COMPLETED));
        r.setCancelledAppointments(countByStatus(a, AppointmentStatus.CANCELLED));
        r.setScheduledAppointments(countByStatus(a, AppointmentStatus.SCHEDULED));
    }

    private void fillAppointmentStats(MonthlyReportResponse r, List<Appointment> a) {
        r.setTotalAppointments(a.size());
        r.setCompletedAppointments(countByStatus(a, AppointmentStatus.COMPLETED));
        r.setCancelledAppointments(countByStatus(a, AppointmentStatus.CANCELLED));
    }

    private int countByStatus(List<Appointment> list, AppointmentStatus status) {
        return (int) list.stream().filter(a -> a.getStatus() == status).count();
    }

    private void fillPaymentStats(DailyReportResponse r, List<Payment> p) {
        r.setCashPayments(sumByMethod(p, PaymentMethod.CASH));
        r.setCardPayments(sumByMethod(p, PaymentMethod.CARD));
        r.setTransferPayments(sumByMethod(p, PaymentMethod.TRANSFER));
        r.setOtherPayments(sumByMethod(p, PaymentMethod.OTHER));
        r.setTotalPayments(sumAll(p));
    }

    private void fillPaymentStats(MonthlyReportResponse r, List<Payment> p) {
        r.setCashPayments(sumByMethod(p, PaymentMethod.CASH));
        r.setCardPayments(sumByMethod(p, PaymentMethod.CARD));
        r.setTransferPayments(sumByMethod(p, PaymentMethod.TRANSFER));
        r.setOtherPayments(sumByMethod(p, PaymentMethod.OTHER));
        r.setTotalPayments(sumAll(p));
    }

    private void fillExpenseStats(DailyReportResponse r, List<Expense> e) {
        r.setCashExpenses(sumExpenseByMethod(e, PaymentMethod.CASH));
        r.setCardExpenses(sumExpenseByMethod(e, PaymentMethod.CARD));
        r.setTransferExpenses(sumExpenseByMethod(e, PaymentMethod.TRANSFER));
        r.setOtherExpenses(sumExpenseByMethod(e, PaymentMethod.OTHER));
        r.setTotalExpenses(e.stream().map(Expense::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private void fillExpenseStats(MonthlyReportResponse r, List<Expense> e) {
        r.setCashExpenses(sumExpenseByMethod(e, PaymentMethod.CASH));
        r.setCardExpenses(sumExpenseByMethod(e, PaymentMethod.CARD));
        r.setTransferExpenses(sumExpenseByMethod(e, PaymentMethod.TRANSFER));
        r.setOtherExpenses(sumExpenseByMethod(e, PaymentMethod.OTHER));
        r.setTotalExpenses(e.stream().map(Expense::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private void calculateNetResult(DailyReportResponse r) {
        r.setNetResult(subtract(r.getTotalPayments(), r.getTotalExpenses()));
    }

    private void calculateNetResult(MonthlyReportResponse r) {
        r.setNetResult(subtract(r.getTotalPayments(), r.getTotalExpenses()));
    }

    private BigDecimal subtract(BigDecimal a, BigDecimal b) {
        return (a != null ? a : BigDecimal.ZERO)
            .subtract(b != null ? b : BigDecimal.ZERO);
    }

    // ─── Top services ─────────────────────────────────────────

    private void fillTopServices(DailyReportResponse r, List<Appointment> appointments) {
        r.setTopServices(buildTopServices(appointments));
    }

    private void fillTopServicesMonthly(MonthlyReportResponse r, List<Appointment> appointments) {
        r.setTopServices(buildTopServicesMonthly(appointments));
    }

    private List<DailyReportResponse.ServiceSummary> buildTopServices(List<Appointment> appointments) {
        Map<Long, DailyReportResponse.ServiceSummary> map = new LinkedHashMap<>();
        for (Appointment apt : appointments) {
            if (apt.getStatus() != AppointmentStatus.COMPLETED) continue;
            for (AppointmentItem item : apt.getServices()) {
                Long key = item.getCatalog().getId();
                map.computeIfAbsent(key, k -> {
                    DailyReportResponse.ServiceSummary s = new DailyReportResponse.ServiceSummary();
                    s.setServiceId(item.getCatalog().getId());
                    s.setServiceName(item.getCatalog().getName());
                    s.setTimesSold(0);
                    s.setTotalRevenue(BigDecimal.ZERO);
                    return s;
                });
                DailyReportResponse.ServiceSummary s = map.get(key);
                s.setTimesSold(s.getTimesSold() + 1);
                s.setTotalRevenue(s.getTotalRevenue().add(item.getPrice()));
            }
        }
        return map.values().stream()
            .sorted((a, b) -> b.getTimesSold() - a.getTimesSold())
            .toList();
    }

    private List<MonthlyReportResponse.ServiceSummary> buildTopServicesMonthly(List<Appointment> appointments) {
        Map<Long, MonthlyReportResponse.ServiceSummary> map = new LinkedHashMap<>();
        for (Appointment apt : appointments) {
            if (apt.getStatus() != AppointmentStatus.COMPLETED) continue;
            for (AppointmentItem item : apt.getServices()) {
                Long key = item.getCatalog().getId();
                map.computeIfAbsent(key, k -> {
                    MonthlyReportResponse.ServiceSummary s = new MonthlyReportResponse.ServiceSummary();
                    s.setServiceId(item.getCatalog().getId());
                    s.setServiceName(item.getCatalog().getName());
                    s.setTimesSold(0);
                    s.setTotalRevenue(BigDecimal.ZERO);
                    return s;
                });
                MonthlyReportResponse.ServiceSummary s = map.get(key);
                s.setTimesSold(s.getTimesSold() + 1);
                s.setTotalRevenue(s.getTotalRevenue().add(item.getPrice()));
            }
        }
        return map.values().stream()
            .sorted((a, b) -> b.getTimesSold() - a.getTimesSold())
            .toList();
    }

    // ─── Daily breakdown (single query optimized) ─────────────

    private void fillDailyBreakdown(
        MonthlyReportResponse r,
        LocalDate start,
        LocalDate end,
        List<Appointment> allMonthAppointments,
        List<Payment> monthPayments,
        List<Expense> monthExpenses
    ) {
        // Group appointments by day in memory (avoids N+1)
        Map<LocalDate, List<Appointment>> appointmentsByDay =
            allMonthAppointments.stream()
                .collect(Collectors.groupingBy(Appointment::getAppointmentDate));

        // Pagos por el día en que se cobraron, con la misma lista de los totales del mes
        // (sin citas canceladas). Así la suma del desglose cuadra con "Ingresos totales".
        Map<LocalDate, BigDecimal> paymentsByDay = monthPayments.stream()
            .filter(p -> p.getPaymentDate() != null)
            .collect(Collectors.groupingBy(
                p -> p.getPaymentDate().toLocalDate(),
                Collectors.reducing(BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)
            ));

        Map<LocalDate, BigDecimal> expensesByDay = monthExpenses.stream()
            .filter(e -> e.getExpenseDate() != null)
            .collect(Collectors.groupingBy(
                e -> e.getExpenseDate().toLocalDate(),
                Collectors.reducing(BigDecimal.ZERO, Expense::getAmount, BigDecimal::add)
            ));

        List<MonthlyReportResponse.DailySummary> breakdown = new ArrayList<>();
        LocalDate current = start;
        while (!current.isAfter(end)) {
            final LocalDate day = current;
            List<Appointment> dayAppointments =
                appointmentsByDay.getOrDefault(day, List.of());

            long count = dayAppointments.size();

            BigDecimal dayPay = paymentsByDay.getOrDefault(day, BigDecimal.ZERO);

            // Antes se sumaban otra vez los pagos; ahora son los gastos de ese día.
            BigDecimal dayExp = expensesByDay.getOrDefault(day, BigDecimal.ZERO);

            MonthlyReportResponse.DailySummary s = new MonthlyReportResponse.DailySummary();
            s.setDay(day.getDayOfMonth());
            s.setAppointments((int) count);
            s.setPayments(dayPay);
            s.setExpenses(dayExp);
            breakdown.add(s);

            current = current.plusDays(1);
        }
        r.setDailyBreakdown(breakdown);
    }

    // ─── Utilities ────────────────────────────────────────────

    private BigDecimal sumByMethod(List<Payment> payments, PaymentMethod method) {
        return payments.stream()
            .filter(p -> p.getPaymentMethod() == method)
            .map(Payment::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumAll(List<Payment> payments) {
        return payments.stream()
            .map(Payment::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumExpenseByMethod(List<Expense> expenses, PaymentMethod method) {
        return expenses.stream()
            .filter(e -> e.getPaymentMethod() == method)
            .map(Expense::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ─── Dashboard Summary (single optimized query set) ──────

    @Override
    public DashboardSummaryResponse getDashboardSummary(Long companyId) {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());

        // 1 query for today's appointments
        List<Appointment> todayApts = appointmentRepository
            .findAllByCompanyIdAndAppointmentDate(companyId, today);

        // Conteo de citas del mes por día y estado (para el mapa de calor y el resumen
        // mensual) sin cargar cada cita con sus servicios.
        List<Object[]> monthCounts = appointmentRepository
            .countByDateAndStatus(companyId, monthStart, monthEnd);

        // Pagos por FECHA de pago (no por fecha de cita) - refleja los cobros reales
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime todayEnd = today.plusDays(1).atStartOfDay().minusNanos(1);
        LocalDateTime monthStartDt = monthStart.atStartOfDay();
        LocalDateTime monthEndDt = monthEnd.plusDays(1).atStartOfDay().minusNanos(1);

        // Una sola consulta: los pagos de hoy salen de los del mes (hoy está dentro del mes).
        List<Payment> monthPayments =
            paymentRepository.findAllByCompanyIdAndPaymentDateBetween(companyId, monthStartDt, monthEndDt);
        List<Payment> todayPayments = monthPayments.stream()
            .filter(p -> p.getPaymentDate() != null
                && !p.getPaymentDate().isBefore(todayStart)
                && !p.getPaymentDate().isAfter(todayEnd))
            .toList();

        // 1 query for expenses (month range covers today too)
        List<Expense> monthExpenses = expenseRepository
            .findAllByCompanyIdAndExpenseDateBetween(
                companyId,
                monthStart.atStartOfDay(),
                monthEnd.plusDays(1).atStartOfDay().minusNanos(1)
            );
        List<Expense> todayExpenses = monthExpenses.stream()
            .filter(e -> e.getExpenseDate().toLocalDate().equals(today))
            .toList();


        // 1 query for cash register
        CashRegister cashReg = cashRegisterRepository
            .findByCompanyIdAndStatus(companyId, CashRegisterStatus.OPEN)
            .orElse(null);

        // Build response
        DashboardSummaryResponse r = new DashboardSummaryResponse();
        r.setCompanyId(companyId);

        // Today stats
        r.setTodayPayments(sumAll(todayPayments));
        r.setTodayAppointments(todayApts.size());
        r.setCashPayments(sumByMethod(todayPayments, PaymentMethod.CASH));
        r.setCardPayments(sumByMethod(todayPayments, PaymentMethod.CARD));
        r.setTransferPayments(sumByMethod(todayPayments, PaymentMethod.TRANSFER));
        r.setOtherPayments(sumByMethod(todayPayments, PaymentMethod.OTHER));

        // Today expenses
        r.setCashExpenses(sumExpenseByMethod(todayExpenses, PaymentMethod.CASH));
        r.setCardExpenses(sumExpenseByMethod(todayExpenses, PaymentMethod.CARD));
        r.setTransferExpenses(sumExpenseByMethod(todayExpenses, PaymentMethod.TRANSFER));
        r.setOtherExpenses(sumExpenseByMethod(todayExpenses, PaymentMethod.OTHER));
        r.setTotalExpenses(todayExpenses.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        r.setTodayNetResult(r.getTodayPayments().subtract(r.getTotalExpenses()));

        // Top services (completed today)
        List<DashboardSummaryResponse.TopServiceSummary> topSvc = new java.util.ArrayList<>();
        java.util.Map<Long, DashboardSummaryResponse.TopServiceSummary> svcMap = new java.util.LinkedHashMap<>();
        todayApts.stream().filter(a -> a.getStatus() == AppointmentStatus.COMPLETED).forEach(apt -> {
            for (AppointmentItem item : apt.getServices()) {
                Long key = item.getCatalog().getId();
                svcMap.computeIfAbsent(key, k -> {
                    DashboardSummaryResponse.TopServiceSummary s = new DashboardSummaryResponse.TopServiceSummary();
                    s.setServiceId(item.getCatalog().getId());
                    s.setServiceName(item.getCatalog().getName());
                    s.setTimesSold(0);
                    s.setTotalRevenue(BigDecimal.ZERO);
                    return s;
                });
                DashboardSummaryResponse.TopServiceSummary s = svcMap.get(key);
                s.setTimesSold(s.getTimesSold() + 1);
                s.setTotalRevenue(s.getTotalRevenue().add(item.getPrice()));
            }
        });
        r.setTopServices(svcMap.values().stream().sorted((a, b) -> b.getTimesSold() - a.getTimesSold()).toList());

        // Today appointments list
        r.setTodayAppointmentsList(todayApts.stream().sorted((a, b) -> {
            String sa = a.getStartTime() != null ? a.getStartTime().toString() : "";
            String sb = b.getStartTime() != null ? b.getStartTime().toString() : "";
            return sa.compareTo(sb);
        }).map(apt -> {
            DashboardSummaryResponse.TodayAppointment t = new DashboardSummaryResponse.TodayAppointment();
            t.setId(apt.getId());
            t.setClientName(clientName(apt));
            t.setStartTime(apt.getStartTime() != null ? apt.getStartTime().toString() : "");
            t.setEndTime(apt.getEndTime() != null ? apt.getEndTime().toString() : "");
            t.setStatus(apt.getStatus().name());
            t.setTotalPrice(apt.getServices().stream().map(AppointmentItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add));
            t.setServiceNames(apt.getServices().stream().map(i -> i.getCatalog().getName()).toList());
            return t;
        }).toList());

        // Recent appointments
        r.setRecentAppointments(todayApts.stream().sorted((a, b) -> {
            String sa = a.getStartTime() != null ? a.getStartTime().toString() : "";
            String sb = b.getStartTime() != null ? b.getStartTime().toString() : "";
            return sb.compareTo(sa);
        }).limit(5).map(apt -> {
            DashboardSummaryResponse.RecentAppointment ra = new DashboardSummaryResponse.RecentAppointment();
            ra.setClientName(clientName(apt));
            ra.setTime(apt.getStartTime() != null ? apt.getStartTime().toString() : "");
            ra.setStatus(apt.getStatus().name());
            return ra;
        }).toList());

        // Appointment counts by date (calendar heatmap)
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        java.util.Map<AppointmentStatus, Integer> monthByStatus = new java.util.EnumMap<>(AppointmentStatus.class);
        int monthTotal = 0;
        for (Object[] row : monthCounts) {
            LocalDate day = (LocalDate) row[0];
            AppointmentStatus status = (AppointmentStatus) row[1];
            int n = ((Number) row[2]).intValue();
            if (day != null) {
                counts.merge(day.toString(), n, Integer::sum);
            }
            monthByStatus.merge(status, n, Integer::sum);
            monthTotal += n;
        }
        r.setAppointmentCountsByDate(counts);

        // Monthly summary
        r.setMonthlyPayments(sumAll(monthPayments));
        r.setMonthlyExpenses(monthExpenses.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        r.setMonthlyNetResult(r.getMonthlyPayments().subtract(r.getMonthlyExpenses()));
        r.setMonthlyTotalAppointments(monthTotal);
        r.setMonthlyCompletedAppointments(monthByStatus.getOrDefault(AppointmentStatus.COMPLETED, 0));
        r.setMonthlyCancelledAppointments(monthByStatus.getOrDefault(AppointmentStatus.CANCELLED, 0));

        // Cash register
        if (cashReg != null) {
            DashboardSummaryResponse.CashRegisterSummary cr = new DashboardSummaryResponse.CashRegisterSummary();
            cr.setId(cashReg.getId());
            cr.setStatus(cashReg.getStatus().name());
            cr.setOpeningAmount(cashReg.getOpeningAmount());

            // Calcular totales de la caja actual
            List<Object[]> paymentsByMethod = paymentRepository
                .sumAmountsByMethodForCashRegister(cashReg.getId());
            List<Object[]> expensesByMethod = expenseRepository
                .sumAmountsByMethodForCashRegister(cashReg.getId());

            BigDecimal totalCashPayments = toBigDecimal(paymentsByMethod, PaymentMethod.CASH);
            BigDecimal totalCardPayments = toBigDecimal(paymentsByMethod, PaymentMethod.CARD);
            BigDecimal totalTransferPayments = toBigDecimal(paymentsByMethod, PaymentMethod.TRANSFER);
            BigDecimal totalOtherPayments = toBigDecimal(paymentsByMethod, PaymentMethod.OTHER);
            BigDecimal totalPay = totalCashPayments
                .add(totalCardPayments)
                .add(totalTransferPayments)
                .add(totalOtherPayments);

            BigDecimal totalCashExpenses = toBigDecimal(expensesByMethod, PaymentMethod.CASH);
            BigDecimal totalCardExpenses = toBigDecimal(expensesByMethod, PaymentMethod.CARD);
            BigDecimal totalTransferExpenses = toBigDecimal(expensesByMethod, PaymentMethod.TRANSFER);
            BigDecimal totalOtherExpenses = toBigDecimal(expensesByMethod, PaymentMethod.OTHER);
            BigDecimal totalExp = totalCashExpenses
                .add(totalCardExpenses)
                .add(totalTransferExpenses)
                .add(totalOtherExpenses);

            cr.setTotalPayments(totalPay);
            cr.setTotalExpenses(totalExp);
            cr.setNetResult(totalPay.subtract(totalExp));

            r.setCashRegister(cr);
        }

        return r;
    }

    /** Nombre del cliente de la cita; los clientes se cargan en lote (default_batch_fetch_size). */
    private String clientName(Appointment apt) {
        if (apt.getClient() == null) {
            return "Cliente";
        }
        String first = apt.getClient().getFirstName() != null ? apt.getClient().getFirstName() : "";
        String last = apt.getClient().getLastName() != null ? apt.getClient().getLastName() : "";
        String name = (first + " " + last).trim();
        return name.isEmpty() ? "Cliente #" + apt.getClient().getId() : name;
    }

    private BigDecimal toBigDecimal(List<Object[]> rows, PaymentMethod method) {
        for (Object[] row : rows) {
            if (method.equals(row[0])) {
                BigDecimal v = (BigDecimal) row[1];
                return v != null ? v : BigDecimal.ZERO;
            }
        }
        return BigDecimal.ZERO;
    }
}
