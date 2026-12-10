package com.bookflow.einvoice.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.*;
import com.bookflow.einvoice.repository.CompanyEInvoiceSettingsRepository;
import com.bookflow.invoice.dto.response.InvoiceResponse;
import com.bookflow.invoice.entity.Invoice;
import com.bookflow.invoice.entity.InvoiceStatus;
import com.bookflow.invoice.repository.InvoiceRepository;
import com.bookflow.invoice.service.InvoiceService;
import com.bookflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Emite ante la DIAN (a través del proveedor activo) la factura de una cita.
 *
 * <p>El consecutivo se toma de la resolución del negocio con la fila bloqueada, así dos
 * cajas no pueden usar el mismo número. Si la DIAN rechaza o el proveedor no responde, la
 * factura conserva su número y se puede reintentar: un documento rechazado no existe para
 * la DIAN, así que su número se reutiliza.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ElectronicInvoiceService {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final CompanyEInvoiceSettingsRepository settingsRepository;
    private final PaymentRepository paymentRepository;
    private final EInvoiceProviders providers;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    /** Crea la factura de la cita si no existe y la emite. */
    public InvoiceResponse emitForAppointment(Long companyId, Long appointmentId) {
        Long invoiceId = invoiceRepository.findByAppointmentIdAndCompanyId(appointmentId, companyId)
            .map(Invoice::getId)
            .orElseGet(() -> invoiceService.create(companyId, appointmentId).getId());
        return emit(companyId, invoiceId);
    }

    public InvoiceResponse emit(Long companyId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findByIdAndCompanyId(invoiceId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la factura con id: " + invoiceId));
        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new BusinessException("La factura está anulada.");
        }
        if (invoice.getEinvoiceStatus() == EInvoiceStatus.ACCEPTED) {
            throw new BusinessException("Esta factura ya fue validada por la DIAN.");
        }

        CompanyEInvoiceSettings settings = settingsRepository.findForUpdate(companyId)
            .orElseThrow(() -> new BusinessException(
                "Primero configura la facturación electrónica en Configuración del negocio."));
        ElectronicInvoiceProvider provider = validate(settings);

        LocalDateTime now = LocalDateTime.now(clock.withZone(BOGOTA));
        long number = reserveNumber(invoice, settings, now.toLocalDate());

        Appointment appointment = invoice.getAppointment();
        Company company = appointment.getCompany();
        ElectronicDocument document = ElectronicDocumentBuilder.build(
            appointment,
            company,
            settings,
            paymentRepository.findAllByAppointmentId(appointment.getId()),
            number,
            now,
            cashierName()
        );

        invoice.setEinvoiceProvider(provider.type());
        invoice.setEinvoiceKind(settings.getDocumentKind());
        invoice.setEinvoiceNumber(document.fullNumber());
        invoice.setEinvoiceCompanyId(companyId);
        invoice.setEinvoiceSentAt(now);

        try {
            ElectronicInvoiceResult result = provider.issue(document);
            invoice.setEinvoiceStatus(result.status());
            invoice.setEinvoiceKey(result.documentKey());
            invoice.setEinvoiceQr(result.qr());
            invoice.setEinvoicePdfUrl(result.pdfUrl());
            invoice.setEinvoiceMessage(truncate(result.message()));
        } catch (EInvoiceProviderException e) {
            invoice.setEinvoiceStatus(EInvoiceStatus.ERROR);
            invoice.setEinvoiceMessage(truncate(e.getMessage()));
        }
        invoiceRepository.save(invoice);
        log.info("Factura electrónica {} de la empresa {}: {}", document.fullNumber(), companyId,
            invoice.getEinvoiceStatus());
        return invoiceService.findById(companyId, invoiceId);
    }

    private ElectronicInvoiceProvider validate(CompanyEInvoiceSettings settings) {
        if (!settings.isEnabled()) {
            throw new BusinessException("La facturación electrónica está apagada para este negocio.");
        }
        ElectronicInvoiceProvider provider = providers.active()
            .filter(ElectronicInvoiceProvider::configured)
            .orElseThrow(() -> new BusinessException(
                "El proveedor de facturación electrónica aún no está configurado en el servidor."));
        if (!provider.supports(settings.getDocumentKind())) {
            throw new BusinessException("El proveedor no permite emitir este tipo de documento.");
        }
        if (provider.requiresAccountId() && isBlank(settings.getProviderAccountId())) {
            throw new BusinessException("Falta el identificador del negocio en el proveedor de facturación.");
        }
        if (isBlank(settings.getResolutionNumber()) || settings.getNextNumber() == null) {
            throw new BusinessException("Falta la resolución de numeración de la DIAN.");
        }
        return provider;
    }

    /** Reutiliza el número de un intento rechazado o toma el siguiente de la resolución. */
    private long reserveNumber(Invoice invoice, CompanyEInvoiceSettings settings, LocalDate today) {
        Long previous = previousNumber(invoice, settings);
        if (previous != null) {
            return previous;
        }
        if (settings.getResolutionValidTo() != null && today.isAfter(settings.getResolutionValidTo())) {
            throw new BusinessException("La resolución de numeración de la DIAN está vencida. Solicita una nueva.");
        }
        long number = settings.getNextNumber();
        if (settings.getRangeTo() != null && number > settings.getRangeTo()) {
            throw new BusinessException("Se agotaron los números de la resolución de la DIAN. Solicita una nueva.");
        }
        settings.setNextNumber(number + 1);
        settingsRepository.save(settings);
        return number;
    }

    private static Long previousNumber(Invoice invoice, CompanyEInvoiceSettings settings) {
        String full = invoice.getEinvoiceNumber();
        if (full == null || invoice.getEinvoiceKind() != settings.getDocumentKind()) {
            return null;
        }
        String prefix = settings.getPrefix() == null ? "" : settings.getPrefix();
        if (!full.startsWith(prefix)) {
            return null;
        }
        try {
            return Long.parseLong(full.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String cashierName() {
        try {
            User user = currentUserService.getCurrentUser();
            return user.getFullName();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > 1000 ? s.substring(0, 997) + "..." : s;
    }
}
