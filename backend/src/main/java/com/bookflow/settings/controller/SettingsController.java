package com.bookflow.settings.controller;

import com.bookflow.settings.dto.SettingsDtos.*;
import com.bookflow.settings.service.BusinessSettingsService;
import com.bookflow.settings.service.WhatsappSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * "Configuración del negocio": datos de la empresa del usuario y su WhatsApp.
 * No lleva companyId en la ruta: siempre es la empresa de quien inició sesión.
 */
@RestController
@RequestMapping("/api/v1/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final BusinessSettingsService businessService;
    private final WhatsappSettingsService whatsappService;

    @GetMapping("/business")
    public BusinessSettingsResponse getBusiness() {
        return businessService.get();
    }

    @PutMapping("/business")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public BusinessSettingsResponse updateBusiness(@Valid @RequestBody UpdateBusinessSettingsRequest request) {
        return businessService.update(request);
    }

    @GetMapping("/whatsapp")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public WhatsappSettingsResponse getWhatsapp() {
        return whatsappService.get();
    }

    @PutMapping("/whatsapp")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public WhatsappSettingsResponse updateWhatsapp(@Valid @RequestBody UpdateWhatsappSettingsRequest request) {
        return whatsappService.update(request);
    }

    @PostMapping("/whatsapp/connect")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public WhatsappConnectionResponse connect() {
        return whatsappService.connect();
    }

    @GetMapping("/whatsapp/status")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public WhatsappConnectionResponse status() {
        return whatsappService.status();
    }

    @PostMapping("/whatsapp/disconnect")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public WhatsappConnectionResponse disconnect() {
        return whatsappService.disconnect();
    }

    @PostMapping("/whatsapp/test")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public ResponseEntity<Void> sendTest(@Valid @RequestBody TestMessageRequest request) {
        whatsappService.sendTest(request);
        return ResponseEntity.noContent().build();
    }
}
