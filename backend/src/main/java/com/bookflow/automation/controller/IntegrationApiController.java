package com.bookflow.automation.controller;

import com.bookflow.automation.dto.ChatDtos.ChatReply;
import com.bookflow.automation.dto.ChatDtos.ChatRequest;
import com.bookflow.automation.dto.IntegrationDtos.*;
import com.bookflow.automation.security.IntegrationPrincipal;
import com.bookflow.automation.service.IntegrationApiService;
import com.bookflow.automation.service.WhatsappMenuBotService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * API para n8n. Se autentica con la cabecera X-Api-Key (una key por empresa).
 */
@RestController
@RequestMapping("/api/v1/integrations/n8n")
@RequiredArgsConstructor
public class IntegrationApiController {

    private final IntegrationApiService service;
    private final WhatsappMenuBotService menuBot;

    /**
     * Bot por menús (sin IA): recibe lo que escribió o tocó el cliente y devuelve
     * los mensajes a enviarle (texto, botones o listas de WhatsApp).
     */
    @PostMapping("/chat")
    public ChatReply chat(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @Valid @RequestBody ChatRequest request
    ) {
        return menuBot.handle(principal.companyId(), request);
    }

    /** Datos del negocio, servicios y profesionales activos. */
    @GetMapping("/context")
    public ContextResponse context(@AuthenticationPrincipal IntegrationPrincipal principal) {
        return service.context(principal.companyId());
    }

    /** Horarios libres para una fecha y una lista de servicios. */
    @GetMapping("/availability")
    public AvailabilityResponse availability(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestParam List<Long> catalogIds,
        @RequestParam(required = false) Long employeeId,
        @RequestParam(defaultValue = "30") int stepMinutes
    ) {
        return service.availability(principal.companyId(), date, catalogIds, employeeId, stepMinutes);
    }

    @GetMapping("/clients/by-phone")
    public ResponseEntity<ClientItem> clientByPhone(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @RequestParam String phone
    ) {
        return service.findClientByPhone(principal.companyId(), phone)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Crea la cita (y el cliente si no existe) desde WhatsApp. */
    @PostMapping("/appointments")
    public ResponseEntity<BookedAppointment> create(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @Valid @RequestBody CreateAppointmentRequest request
    ) {
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(service.createAppointment(principal.companyId(), request));
    }

    /** Próximas citas programadas del cliente con ese teléfono. */
    @GetMapping("/appointments")
    public List<BookedAppointment> upcoming(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @RequestParam String phone
    ) {
        return service.upcomingAppointments(principal.companyId(), phone);
    }

    @PostMapping("/appointments/{id}/cancel")
    public ResponseEntity<Void> cancel(
        @AuthenticationPrincipal IntegrationPrincipal principal,
        @PathVariable Long id,
        @Valid @RequestBody CancelAppointmentRequest request
    ) {
        service.cancelAppointment(principal.companyId(), id, request.phone());
        return ResponseEntity.noContent().build();
    }
}
