package com.bookflow.automation.controller;

import com.bookflow.automation.dto.IntegrationSettingsDtos.*;
import com.bookflow.automation.service.IntegrationSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Configuración de la integración n8n/WhatsApp de una empresa (solo administradores).
 */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/integrations/n8n")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
public class IntegrationSettingsController {

    private final IntegrationSettingsService service;

    @GetMapping
    public SettingsResponse get(@PathVariable Long companyId) {
        return service.get(companyId);
    }

    @PutMapping
    public SettingsResponse update(
        @PathVariable Long companyId,
        @Valid @RequestBody UpdateSettingsRequest request
    ) {
        return service.update(companyId, request);
    }

    @PostMapping("/api-key")
    public ApiKeyResponse rotateApiKey(@PathVariable Long companyId) {
        return service.rotateApiKey(companyId);
    }

    @DeleteMapping("/api-key")
    public ResponseEntity<Void> revokeApiKey(@PathVariable Long companyId) {
        service.revokeApiKey(companyId);
        return ResponseEntity.noContent().build();
    }
}
