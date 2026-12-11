package com.bookflow.appointment.service;

import com.bookflow.appointment.dto.request.AppointmentDepositRequest;
import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.payment.dto.request.CreatePaymentRequest;
import com.bookflow.payment.entity.PaymentMethod;
import com.bookflow.cash.repository.CashRegisterRepository;
import com.bookflow.payment.service.PaymentService;
import com.bookflow.appointment.dto.request.ApplyCouponRequest;
import com.bookflow.appointment.dto.request.AppointmentServiceRequest;
import com.bookflow.appointment.dto.request.CreateAppointmentRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.mapper.AppointmentMapper;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.payment.repository.PaymentRepository;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.appointment.service.impl.AppointmentServiceImpl;
import com.bookflow.appointment.service.support.AppointmentCouponHandler;
import com.bookflow.appointment.service.support.AppointmentItemFactory;
import com.bookflow.appointment.service.support.AppointmentLookup;
import com.bookflow.appointment.service.support.AppointmentResponseBuilder;
import com.bookflow.appointment.service.support.AppointmentValidator;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.entity.CatalogStatus;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.client.entity.Client;
import com.bookflow.client.entity.ClientStatus;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.entity.EmployeeStatus;
import com.bookflow.employee.repository.EmployeeRepository;
import com.bookflow.promotion.entity.DiscountType;
import com.bookflow.promotion.entity.Promotion;
import com.bookflow.promotion.entity.PromotionStatus;
import com.bookflow.promotion.service.PromotionService;
import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import com.bookflow.schedule.entity.ScheduleStatus;
import com.bookflow.schedule.repository.ScheduleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AppointmentServiceImplTest {

    private static final Long COMPANY_ID = 1L;

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentMapper appointmentMapper;
    @Mock private CompanyRepository companyRepository;
    @Mock private ClientRepository clientRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private CatalogRepository catalogRepository;
    @Mock private ScheduleRepository scheduleRepository;
    @Mock private PromotionService promotionService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private CashRegisterRepository cashRegisterRepository;
    @Mock private PaymentService paymentService;

    private AppointmentServiceImpl appointmentService;

    private Company company;
    private Client client;
    private Employee employee;
    private Catalog haircut;
    private LocalDate date;

    @BeforeEach
    void setUp() {
        // Piezas reales sobre repositorios simulados: se prueba el comportamiento completo
        AppointmentLookup lookup = new AppointmentLookup(
            appointmentRepository, companyRepository, clientRepository,
            employeeRepository, catalogRepository);
        AppointmentValidator validator = new AppointmentValidator(
            appointmentRepository, scheduleRepository, cashRegisterRepository);
        appointmentService = new AppointmentServiceImpl(
            appointmentRepository,
            lookup,
            validator,
            new AppointmentItemFactory(lookup, validator),
            new AppointmentCouponHandler(promotionService),
            new AppointmentResponseBuilder(appointmentMapper, paymentRepository),
            paymentService);

        company = new Company();
        company.setId(COMPANY_ID);

        client = new Client();
        client.setId(10L);
        client.setCompany(company);
        client.setStatus(ClientStatus.ACTIVE);

        employee = new Employee();
        employee.setId(20L);
        employee.setCompany(company);
        employee.setStatus(EmployeeStatus.ACTIVE);

        haircut = new Catalog();
        haircut.setId(30L);
        haircut.setCompany(company);
        haircut.setStatus(CatalogStatus.ACTIVE);
        haircut.setPrice(new BigDecimal("50000"));
        haircut.setDurationMinutes(30);

        date = LocalDate.now().plusDays(1);

        Schedule schedule = new Schedule();
        schedule.setStartTime(LocalTime.of(8, 0));
        schedule.setEndTime(LocalTime.of(18, 0));
        schedule.setStatus(ScheduleStatus.ACTIVE);

        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        when(clientRepository.findById(10L)).thenReturn(Optional.of(client));
        when(employeeRepository.findById(20L)).thenReturn(Optional.of(employee));
        when(catalogRepository.findById(30L)).thenReturn(Optional.of(haircut));
        when(scheduleRepository.findAllByEmployeeIdAndDayOfWeekAndStatus(
            eq(20L), any(ScheduleDay.class), eq(ScheduleStatus.ACTIVE)))
            .thenReturn(List.of(schedule));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date))
            .thenReturn(new ArrayList<>());
        when(appointmentRepository.save(any(Appointment.class)))
            .thenAnswer(inv -> inv.getArgument(0));
        when(appointmentMapper.toResponse(any(Appointment.class)))
            .thenAnswer(inv -> new AppointmentResponse());
    }

    private CreateAppointmentRequest request(LocalTime start) {
        AppointmentServiceRequest service = new AppointmentServiceRequest();
        service.setCatalogId(30L);
        CreateAppointmentRequest req = new CreateAppointmentRequest();
        req.setClientId(10L);
        req.setEmployeeId(20L);
        req.setAppointmentDate(date);
        req.setStartTime(start);
        req.setServices(List.of(service));
        return req;
    }

    private Appointment existing(AppointmentStatus status, LocalTime start, LocalTime end) {
        Appointment a = new Appointment();
        a.setId(99L);
        a.setStatus(status);
        a.setStartTime(start);
        a.setEndTime(end);
        a.setAppointmentDate(date);
        return a;
    }

    private Appointment appointmentWithSubtotal(String price) {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        AppointmentItem item = new AppointmentItem();
        item.setPrice(new BigDecimal(price));
        item.setDurationMinutes(30);
        a.getServices().add(item);
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        return a;
    }

    private Promotion coupon(Long id, DiscountType type, String value) {
        Promotion p = new Promotion();
        p.setId(id);
        p.setCode("CODE" + id);
        p.setStatus(PromotionStatus.ACTIVE);
        p.setDiscountType(type);
        p.setDiscountValue(new BigDecimal(value));
        p.setStartDate(LocalDateTime.now().minusDays(1));
        p.setEndDate(LocalDateTime.now().plusDays(1));
        p.setUsedCount(0);
        when(promotionService.findEntityByCode(COMPANY_ID, p.getCode())).thenReturn(p);
        return p;
    }

    private ApplyCouponRequest couponRequest(String code) {
        ApplyCouponRequest r = new ApplyCouponRequest();
        r.setCode(code);
        return r;
    }

    // ---------- abono obligatorio ----------

    private void requireDeposit(String amount) {
        haircut.setDepositRequired(true);
        haircut.setDepositAmount(new BigDecimal(amount));
    }

    private AppointmentDepositRequest deposit(String amount) {
        AppointmentDepositRequest d = new AppointmentDepositRequest();
        d.setAmount(new BigDecimal(amount));
        d.setPaymentMethod(PaymentMethod.TRANSFER);
        return d;
    }

    @Test
    void create_serviceRequiresDeposit_withoutDeposit_throws() {
        requireDeposit("20000");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
        assertTrue(ex.getMessage().contains("abono"));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void create_serviceRequiresDeposit_depositTooSmall_throws() {
        requireDeposit("20000");
        CreateAppointmentRequest req = request(LocalTime.of(10, 0));
        req.setDeposit(deposit("10000"));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.create(COMPANY_ID, req));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void create_withDeposit_noOpenCashRegister_throws() {
        requireDeposit("20000");
        when(cashRegisterRepository.findByCompanyIdAndStatus(COMPANY_ID, CashRegisterStatus.OPEN))
            .thenReturn(Optional.empty());
        CreateAppointmentRequest req = request(LocalTime.of(10, 0));
        req.setDeposit(deposit("20000"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, req));
        assertTrue(ex.getMessage().contains("caja"));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void create_withDeposit_registersPaymentAndSnapshotsDeposit() {
        requireDeposit("20000");
        when(cashRegisterRepository.findByCompanyIdAndStatus(COMPANY_ID, CashRegisterStatus.OPEN))
            .thenReturn(Optional.of(new CashRegister()));
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(77L);
            return a;
        });
        CreateAppointmentRequest req = request(LocalTime.of(10, 0));
        req.setDeposit(deposit("25000"));

        AppointmentResponse response = appointmentService.create(COMPANY_ID, req);

        ArgumentCaptor<CreatePaymentRequest> payment = ArgumentCaptor.forClass(CreatePaymentRequest.class);
        verify(paymentService).create(eq(COMPANY_ID), eq(77L), payment.capture());
        assertEquals(new BigDecimal("25000"), payment.getValue().getAmount());
        assertEquals(PaymentMethod.TRANSFER, payment.getValue().getPaymentMethod());
        assertEquals("Abono al agendar", payment.getValue().getNotes());
        assertEquals(new BigDecimal("20000"), response.getDepositRequired());
    }

    @Test
    void createWithPendingDeposit_allowsBookingWithoutDeposit() {
        requireDeposit("20000");

        AppointmentResponse response =
            appointmentService.createWithPendingDeposit(COMPANY_ID, request(LocalTime.of(10, 0)));

        verify(appointmentRepository).save(any(Appointment.class));
        verifyNoInteractions(paymentService);
        assertEquals(new BigDecimal("20000"), response.getDepositRequired());
        assertTrue(response.isDepositPending());
    }

    @Test
    void create_serviceWithoutDeposit_noDepositNeeded() {
        AppointmentResponse response = appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0)));

        verifyNoInteractions(paymentService);
        assertEquals(0, response.getDepositRequired().signum());
        assertFalse(response.isDepositPending());
    }

    // ---------- create ----------

    @Test
    void create_success_computesEndTimeAndTotals() {
        AppointmentResponse response = appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0)));

        ArgumentCaptor<Appointment> captor = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(captor.capture());
        Appointment saved = captor.getValue();
        assertEquals(LocalTime.of(10, 30), saved.getEndTime());
        assertEquals(AppointmentStatus.SCHEDULED, saved.getStatus());
        assertEquals(1, saved.getServices().size());
        assertEquals(new BigDecimal("50000"), response.getTotalPrice());
        assertEquals(30, response.getTotalDurationMinutes());
    }

    @Test
    void create_pastDate_throws() {
        CreateAppointmentRequest req = request(LocalTime.of(10, 0));
        req.setAppointmentDate(LocalDate.now().minusDays(1));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.create(COMPANY_ID, req));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void create_clientFromOtherCompany_throws() {
        Company other = new Company();
        other.setId(2L);
        client.setCompany(other);

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_inactiveEmployee_throws() {
        employee.setStatus(EmployeeStatus.INACTIVE);

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_inactiveService_throws() {
        haircut.setStatus(CatalogStatus.INACTIVE);

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_outsideSchedule_throws() {
        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(17, 45))));
    }

    @Test
    void create_overlappingAppointment_throws() {
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date))
            .thenReturn(List.of(existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 15), LocalTime.of(11, 0))));

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_overlapWithCancelledAppointment_isAllowed() {
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date))
            .thenReturn(List.of(existing(AppointmentStatus.CANCELLED, LocalTime.of(10, 0), LocalTime.of(10, 30))));

        assertDoesNotThrow(() -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_backToBackAppointment_isAllowed() {
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date))
            .thenReturn(List.of(existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 30), LocalTime.of(10, 0))));

        assertDoesNotThrow(() -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    // ---------- update ----------

    private UpdateAppointmentRequest updateRequest(LocalTime start) {
        CreateAppointmentRequest base = request(start);
        UpdateAppointmentRequest req = new UpdateAppointmentRequest();
        req.setClientId(base.getClientId());
        req.setEmployeeId(base.getEmployeeId());
        req.setAppointmentDate(base.getAppointmentDate());
        req.setStartTime(base.getStartTime());
        req.setServices(base.getServices());
        req.setNotes("Cambio de hora");
        return req;
    }

    @Test
    void update_movesAppointmentAndReplacesServices() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        a.getServices().add(new AppointmentItem());
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        // La propia cita no cuenta como solapamiento
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));

        appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(9, 15)));

        assertEquals(LocalTime.of(9, 15), a.getStartTime());
        assertEquals(LocalTime.of(9, 45), a.getEndTime());
        assertEquals("Cambio de hora", a.getNotes());
        assertEquals(1, a.getServices().size());
        assertSame(haircut, a.getServices().get(0).getCatalog());
    }

    @Test
    void update_cancelledAppointment_throws() {
        Appointment a = existing(AppointmentStatus.CANCELLED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0))));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void update_completedAppointment_throws() {
        Appointment a = existing(AppointmentStatus.COMPLETED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0))));
        assertEquals(AppointmentServiceImpl.CANNOT_EDIT_COMPLETED, ex.getMessage());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void update_newTotalBelowPaid_throws() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));
        // Ya pagó 80.000 y el nuevo servicio cuesta 50.000
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(new BigDecimal("80000"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0))));
        assertEquals(AppointmentServiceImpl.TOTAL_BELOW_PAID, ex.getMessage());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void update_paidAmountCoveredByNewTotal_saves() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(new BigDecimal("20000"));

        appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0)));

        verify(appointmentRepository).save(a);
    }

    @Test
    void update_overlapWithAnotherAppointment_throws() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        Appointment other = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        other.setId(100L);
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a, other));

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0))));
    }

    // ---------- servicios del empleado ----------

    private Catalog otherService() {
        Catalog beard = new Catalog();
        beard.setId(31L);
        beard.setCompany(company);
        beard.setStatus(CatalogStatus.ACTIVE);
        return beard;
    }

    @Test
    void create_employeeWithoutMarkedServices_canDoAnyService() {
        assertDoesNotThrow(() -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_employeeOffersService_ok() {
        employee.getServices().add(haircut);

        assertDoesNotThrow(() -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
    }

    @Test
    void create_employeeDoesNotOfferService_throws() {
        employee.setName("Ana");
        employee.getServices().add(otherService());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.create(COMPANY_ID, request(LocalTime.of(10, 0))));
        assertTrue(ex.getMessage().contains("Ana no ofrece"));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void update_sameEmployeeAndServices_skipsServiceCheck() {
        // Cita de antes de marcar servicios: se puede seguir moviendo de hora.
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        a.setEmployee(employee);
        AppointmentItem item = new AppointmentItem();
        item.setCatalog(haircut);
        a.getServices().add(item);
        employee.getServices().add(otherService());
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));

        assertDoesNotThrow(() -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(9, 15))));
    }

    // ---------- status ----------

    @Test
    void findById_otherTenant_throwsNotFound() {
        when(appointmentRepository.findByIdAndCompanyId(99L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> appointmentService.findById(2L, 99L));
    }

    @Test
    void complete_fromScheduled_setsCompleted() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        a.setAppointmentDate(java.time.LocalDate.now().minusDays(1));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        appointmentService.complete(COMPANY_ID, 99L);

        assertEquals(AppointmentStatus.COMPLETED, a.getStatus());
    }

    @Test
    void complete_beforeStart_throws() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        a.setAppointmentDate(java.time.LocalDate.now().plusDays(1));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.complete(COMPANY_ID, 99L));
        assertEquals(AppointmentStatus.SCHEDULED, a.getStatus());
    }

    @Test
    void cancel_withPayments_throws() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(new java.math.BigDecimal("10000"));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.cancel(COMPANY_ID, 99L));
        assertEquals(AppointmentServiceImpl.CANNOT_CANCEL_PAID, e.getMessage());
        assertEquals(AppointmentStatus.SCHEDULED, a.getStatus());
    }

    @Test
    void cancel_withoutPayments_cancels() {
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(java.math.BigDecimal.ZERO);

        appointmentService.cancel(COMPANY_ID, 99L);

        assertEquals(AppointmentStatus.CANCELLED, a.getStatus());
    }

    @Test
    void complete_fromCancelled_throws() {
        Appointment a = existing(AppointmentStatus.CANCELLED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.complete(COMPANY_ID, 99L));
    }

    @Test
    void cancel_fromCompleted_throws() {
        Appointment a = existing(AppointmentStatus.COMPLETED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(java.math.BigDecimal.ZERO);

        assertThrows(IllegalArgumentException.class, () -> appointmentService.cancel(COMPANY_ID, 99L));
        assertEquals(AppointmentStatus.COMPLETED, a.getStatus());
    }

    @Test
    void update_toServiceWithDeposit_withoutDeposit_throws() {
        requireDeposit("20000");
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(BigDecimal.ZERO);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0))));
        assertTrue(ex.getMessage().contains("exige un abono"));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void update_toServiceWithDeposit_alreadyPaid_saves() {
        requireDeposit("20000");
        Appointment a = existing(AppointmentStatus.SCHEDULED, LocalTime.of(9, 0), LocalTime.of(9, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));
        when(appointmentRepository.findAllByEmployeeIdAndAppointmentDate(20L, date)).thenReturn(List.of(a));
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(new BigDecimal("20000"));

        appointmentService.update(COMPANY_ID, 99L, updateRequest(LocalTime.of(10, 0)));

        verify(appointmentRepository).save(a);
    }

    @Test
    void create_moreThanAYearAhead_throws() {
        CreateAppointmentRequest req = request(LocalTime.of(10, 0));
        req.setAppointmentDate(LocalDate.now().plusYears(1).plusDays(1));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.create(COMPANY_ID, req));
    }

    @Test
    void cancel_fromCancelled_throws() {
        Appointment a = existing(AppointmentStatus.CANCELLED, LocalTime.of(10, 0), LocalTime.of(10, 30));
        when(appointmentRepository.findByIdAndCompanyId(99L, COMPANY_ID)).thenReturn(Optional.of(a));

        assertThrows(IllegalArgumentException.class, () -> appointmentService.cancel(COMPANY_ID, 99L));
    }

    // ---------- coupons ----------

    @Test
    void applyCoupon_percentageOver100_isCappedAtSubtotal() {
        Appointment a = appointmentWithSubtotal("25000");
        coupon(7L, DiscountType.PERCENTAGE, "150");

        appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE7"));

        assertEquals(0, new BigDecimal("25000").compareTo(a.getCouponDiscountAmount()));
    }

    @Test
    void applyCoupon_leavingTotalBelowPaid_throws() {
        appointmentWithSubtotal("25000");
        coupon(8L, DiscountType.FIXED, "10000");
        when(paymentService.calculateTotalPaid(COMPANY_ID, 99L)).thenReturn(new BigDecimal("25000"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE8")));
        assertEquals(AppointmentServiceImpl.TOTAL_BELOW_PAID, ex.getMessage());
    }

    @Test
    void applyCoupon_percentage_calculatesDiscountAndCountsUse() {
        Appointment a = appointmentWithSubtotal("50000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");

        appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1"));

        assertEquals(new BigDecimal("5000.00"), a.getCouponDiscountAmount());
        assertSame(p, a.getPromotion());
        verify(promotionService).incrementUsedCount(p);
        verify(promotionService, never()).decrementUsedCount(any());
    }

    @Test
    void applyCoupon_fixedDiscount_isCappedAtSubtotal() {
        Appointment a = appointmentWithSubtotal("20000");
        coupon(1L, DiscountType.FIXED, "30000");

        appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1"));

        assertEquals(new BigDecimal("20000.00"), a.getCouponDiscountAmount());
    }

    @Test
    void applyCoupon_expired_throws() {
        appointmentWithSubtotal("50000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");
        p.setEndDate(LocalDateTime.now().minusHours(1));

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1")));
        verify(promotionService, never()).incrementUsedCount(any());
    }

    @Test
    void applyCoupon_usageLimitReached_throws() {
        appointmentWithSubtotal("50000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");
        p.setMaxUses(3);
        p.setUsedCount(3);

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1")));
    }

    @Test
    void applyCoupon_belowMinPurchase_throws() {
        appointmentWithSubtotal("20000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");
        p.setMinPurchase(new BigDecimal("30000"));

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1")));
    }

    @Test
    void applyCoupon_sameCouponTwice_throwsAndDoesNotCountAgain() {
        Appointment a = appointmentWithSubtotal("50000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");
        a.setPromotion(p);

        assertThrows(IllegalArgumentException.class,
            () -> appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE1")));
        verify(promotionService, never()).incrementUsedCount(any());
    }

    @Test
    void applyCoupon_replacingCoupon_releasesPreviousUse() {
        Appointment a = appointmentWithSubtotal("50000");
        Promotion previous = coupon(1L, DiscountType.PERCENTAGE, "10");
        Promotion next = coupon(2L, DiscountType.PERCENTAGE, "20");
        a.setPromotion(previous);

        appointmentService.applyCoupon(COMPANY_ID, 99L, couponRequest("CODE2"));

        verify(promotionService).decrementUsedCount(previous);
        verify(promotionService).incrementUsedCount(next);
        assertSame(next, a.getPromotion());
    }

    @Test
    void removeCoupon_releasesUseAndClearsDiscount() {
        Appointment a = appointmentWithSubtotal("50000");
        Promotion p = coupon(1L, DiscountType.PERCENTAGE, "10");
        a.setPromotion(p);
        a.setCouponDiscountAmount(new BigDecimal("5000"));

        appointmentService.removeCoupon(COMPANY_ID, 99L);

        verify(promotionService).decrementUsedCount(p);
        assertNull(a.getPromotion());
        assertNull(a.getCouponDiscountAmount());
    }

    @Test
    void removeCoupon_withoutCoupon_doesNotTouchCounts() {
        appointmentWithSubtotal("50000");

        appointmentService.removeCoupon(COMPANY_ID, 99L);

        verify(promotionService, never()).decrementUsedCount(any());
    }

    @Test
    void findPageForPayments_payableAsksOnlyForAppointmentsWithBalance() {
        when(appointmentRepository.findPageForPayments(eq(COMPANY_ID), any(), anyBoolean(), any()))
            .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

        appointmentService.findPageForPayments(COMPANY_ID, "payable",
            org.springframework.data.domain.PageRequest.of(2, 24));

        verify(appointmentRepository).findPageForPayments(
            COMPANY_ID,
            List.of(AppointmentStatus.SCHEDULED, AppointmentStatus.COMPLETED),
            true,
            org.springframework.data.domain.PageRequest.of(2, 24));
    }

    @Test
    void findPageForPayments_statusFilterDoesNotRequireBalance() {
        when(appointmentRepository.findPageForPayments(eq(COMPANY_ID), any(), anyBoolean(), any()))
            .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

        appointmentService.findPageForPayments(COMPANY_ID, "completed",
            org.springframework.data.domain.PageRequest.of(0, 24));

        verify(appointmentRepository).findPageForPayments(
            COMPANY_ID, List.of(AppointmentStatus.COMPLETED), false,
            org.springframework.data.domain.PageRequest.of(0, 24));
    }

    @Test
    void findPageForPayments_rejectsUnknownFilter() {
        assertThrows(IllegalArgumentException.class, () -> appointmentService.findPageForPayments(
            COMPANY_ID, "whatever", org.springframework.data.domain.PageRequest.of(0, 24)));
    }
}
