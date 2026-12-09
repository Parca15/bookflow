package com.bookflow.einvoice;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.client.entity.Client;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.*;
import com.bookflow.einvoice.repository.CompanyEInvoiceSettingsRepository;
import com.bookflow.einvoice.service.ElectronicInvoiceService;
import com.bookflow.invoice.dto.response.InvoiceResponse;
import com.bookflow.invoice.entity.Invoice;
import com.bookflow.invoice.entity.InvoiceStatus;
import com.bookflow.invoice.repository.InvoiceRepository;
import com.bookflow.invoice.service.InvoiceService;
import com.bookflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ElectronicInvoiceServiceTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceService invoiceService;
    @Mock private CompanyEInvoiceSettingsRepository settingsRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private EInvoiceProviders providers;
    @Mock private CurrentUserService currentUserService;
    @Mock private ElectronicInvoiceProvider provider;

    private ElectronicInvoiceService service;
    private Invoice invoice;
    private CompanyEInvoiceSettings settings;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T23:00:00Z"), ZoneId.of("UTC"));
        service = new ElectronicInvoiceService(invoiceRepository, invoiceService, settingsRepository,
            paymentRepository, providers, currentUserService, clock);

        Company company = new Company();
        company.setId(1L);
        company.setEmail("salon@example.com");
        Client client = new Client();
        client.setFirstName("Ana");
        client.setLastName("Pérez");
        client.setDocumentType("CC");
        AppointmentItem item = new AppointmentItem();
        item.setPrice(new BigDecimal("50000"));
        Appointment appointment = new Appointment();
        appointment.setId(55L);
        appointment.setCompany(company);
        appointment.setClient(client);
        appointment.setServices(new ArrayList<>(List.of(item)));

        invoice = new Invoice();
        invoice.setId(9L);
        invoice.setAppointment(appointment);
        invoice.setStatus(InvoiceStatus.ISSUED);

        settings = new CompanyEInvoiceSettings();
        settings.setCompanyId(1L);
        settings.setEnabled(true);
        settings.setProviderAccountId("uuid-1");
        settings.setResolutionNumber("18760000001");
        settings.setPrefix("FE");
        settings.setRangeFrom(1L);
        settings.setRangeTo(5000L);
        settings.setNextNumber(10L);
        settings.setResolutionValidTo(LocalDate.of(2027, 12, 31));

        when(invoiceRepository.findByIdAndCompanyId(9L, 1L)).thenReturn(Optional.of(invoice));
        when(settingsRepository.findForUpdate(1L)).thenReturn(Optional.of(settings));
        when(providers.active()).thenReturn(Optional.of(provider));
        when(provider.configured()).thenReturn(true);
        when(provider.requiresAccountId()).thenReturn(true);
        when(provider.supports(any())).thenReturn(true);
        when(provider.type()).thenReturn(EInvoiceProviderType.MATIAS);
        when(paymentRepository.findAllByAppointmentId(55L)).thenReturn(List.of());
        when(invoiceService.findById(1L, 9L)).thenReturn(new InvoiceResponse());
    }

    @Test
    void aceptada_guardaCufeYAvanzaElConsecutivo() {
        when(provider.issue(any())).thenReturn(
            new ElectronicInvoiceResult(EInvoiceStatus.ACCEPTED, "cufe-1", "qr", "pdf", "ok"));

        service.emit(1L, 9L);

        ArgumentCaptor<ElectronicDocument> doc = ArgumentCaptor.forClass(ElectronicDocument.class);
        verify(provider).issue(doc.capture());
        assertEquals("FE10", doc.getValue().fullNumber());
        // Hora de Colombia: 23:00 UTC = 18:00 en Bogotá
        assertEquals(18, doc.getValue().issuedAt().getHour());
        assertEquals(11L, settings.getNextNumber());
        assertEquals(EInvoiceStatus.ACCEPTED, invoice.getEinvoiceStatus());
        assertEquals("cufe-1", invoice.getEinvoiceKey());
        assertEquals("FE10", invoice.getEinvoiceNumber());
    }

    @Test
    void rechazada_alReintentarUsaElMismoNumero() {
        when(provider.issue(any()))
            .thenReturn(new ElectronicInvoiceResult(EInvoiceStatus.REJECTED, null, null, null, "FAD06"))
            .thenReturn(new ElectronicInvoiceResult(EInvoiceStatus.ACCEPTED, "cufe-2", null, null, null));

        service.emit(1L, 9L);
        assertEquals(EInvoiceStatus.REJECTED, invoice.getEinvoiceStatus());
        assertEquals("FAD06", invoice.getEinvoiceMessage());

        service.emit(1L, 9L);
        ArgumentCaptor<ElectronicDocument> doc = ArgumentCaptor.forClass(ElectronicDocument.class);
        verify(provider, times(2)).issue(doc.capture());
        assertEquals("FE10", doc.getAllValues().get(1).fullNumber());
        assertEquals(11L, settings.getNextNumber());
        assertEquals(EInvoiceStatus.ACCEPTED, invoice.getEinvoiceStatus());
    }

    @Test
    void proveedorCaido_quedaEnErrorSinLanzar() {
        when(provider.issue(any())).thenThrow(new EInvoiceProviderException("sin conexión"));

        InvoiceResponse response = service.emit(1L, 9L);

        assertNotNull(response);
        assertEquals(EInvoiceStatus.ERROR, invoice.getEinvoiceStatus());
        assertEquals("sin conexión", invoice.getEinvoiceMessage());
        verify(invoiceRepository).save(invoice);
    }

    @Test
    void yaAceptada_noSeReenvia() {
        invoice.setEinvoiceStatus(EInvoiceStatus.ACCEPTED);
        assertThrows(BusinessException.class, () -> service.emit(1L, 9L));
        verify(provider, never()).issue(any());
    }

    @Test
    void rangoAgotado() {
        settings.setNextNumber(5001L);
        BusinessException e = assertThrows(BusinessException.class, () -> service.emit(1L, 9L));
        assertTrue(e.getMessage().contains("agotaron"));
    }

    @Test
    void resolucionVencida() {
        settings.setResolutionValidTo(LocalDate.of(2026, 1, 1));
        assertThrows(BusinessException.class, () -> service.emit(1L, 9L));
    }

    @Test
    void apagada_oSinProveedor() {
        settings.setEnabled(false);
        assertThrows(BusinessException.class, () -> service.emit(1L, 9L));

        settings.setEnabled(true);
        when(provider.configured()).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.emit(1L, 9L));
    }

    @Test
    void sinFacturaPrevia_laCreaYLaEmite() {
        when(invoiceRepository.findByAppointmentIdAndCompanyId(55L, 1L)).thenReturn(Optional.empty());
        InvoiceResponse created = new InvoiceResponse();
        created.setId(9L);
        when(invoiceService.create(1L, 55L)).thenReturn(created);
        when(provider.issue(any())).thenReturn(
            new ElectronicInvoiceResult(EInvoiceStatus.ACCEPTED, "cufe", null, null, null));

        service.emitForAppointment(1L, 55L);

        verify(invoiceService).create(1L, 55L);
        verify(provider).issue(any());
    }
}
