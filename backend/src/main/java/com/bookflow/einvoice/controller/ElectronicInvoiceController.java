package com.bookflow.einvoice.controller;

import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.EInvoiceSettingsResponse;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.EInvoiceStatusResponse;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.UpdateEInvoiceSettingsRequest;
import com.bookflow.einvoice.service.EInvoiceSettingsService;
import com.bookflow.einvoice.service.ElectronicInvoiceService;
import com.bookflow.invoice.dto.response.InvoiceResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ElectronicInvoiceController {

    private final ElectronicInvoiceService electronicInvoiceService;
    private final EInvoiceSettingsService settingsService;

    /** Crea (si hace falta) y emite ante la DIAN la factura de una cita. */
    @PostMapping("/companies/{companyId}/invoices/appointment/{appointmentId}/electronic")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public InvoiceResponse emitForAppointment(@PathVariable Long companyId, @PathVariable Long appointmentId) {
        return electronicInvoiceService.emitForAppointment(companyId, appointmentId);
    }

    /** Emite o reintenta una factura existente. */
    @PostMapping("/companies/{companyId}/invoices/{id}/electronic")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
    public InvoiceResponse emit(@PathVariable Long companyId, @PathVariable Long id) {
        return electronicInvoiceService.emit(companyId, id);
    }

    @GetMapping("/settings/einvoice/status")
    public EInvoiceStatusResponse status() {
        return settingsService.status();
    }

    @GetMapping("/settings/einvoice")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public EInvoiceSettingsResponse getSettings() {
        return settingsService.get();
    }

    @PutMapping("/settings/einvoice")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public EInvoiceSettingsResponse updateSettings(@Valid @RequestBody UpdateEInvoiceSettingsRequest request) {
        return settingsService.update(request);
    }
}
