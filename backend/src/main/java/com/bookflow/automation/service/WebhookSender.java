package com.bookflow.automation.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.AppointmentEventPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Envía eventos al webhook de n8n.
 *
 * Cabeceras:
 *   X-Bookflow-Event  nombre del evento (appointment.created, ...)
 *   X-Bookflow-Token  secreto compartido; en n8n se valida con una credencial "Header Auth"
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookSender {

    static final int MAX_ATTEMPTS = 3;

    private final AutomationProperties properties;
    private final RestClient automationRestClient;
    private final ObjectMapper objectMapper;

    /** @return true si n8n respondió 2xx. */
    public boolean send(AppointmentEventPayload payload) {
        if (!properties.webhookConfigured()) {
            log.debug("automation.webhook-url no está configurada; se omite {}", payload.event());
            return false;
        }
        if (properties.getWebhookSecret() == null || properties.getWebhookSecret().isBlank()) {
            log.error("automation.webhook-secret está vacío; no se envían eventos sin autenticación");
            return false;
        }

        String body;
        try {
            body = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.error("No se pudo serializar el evento {}", payload.event(), e);
            return false;
        }

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                automationRestClient.post()
                    .uri(properties.getWebhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Bookflow-Event", payload.event())
                    .header("X-Bookflow-Token", properties.getWebhookSecret())
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
                return true;
            } catch (RestClientException e) {
                log.warn(
                    "Fallo enviando {} de la cita {} a n8n (intento {}/{}): {}",
                    payload.event(), payload.appointment().id(), attempt, MAX_ATTEMPTS, e.getMessage()
                );
                sleepBeforeRetry(attempt);
            }
        }
        return false;
    }

    private static void sleepBeforeRetry(int attempt) {
        if (attempt >= MAX_ATTEMPTS) {
            return;
        }
        try {
            Thread.sleep(1000L * attempt * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
