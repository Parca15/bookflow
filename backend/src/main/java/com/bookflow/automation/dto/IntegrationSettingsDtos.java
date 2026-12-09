package com.bookflow.automation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDateTime;

/** DTOs de la pantalla de configuración (usuarios con JWT). */
public final class IntegrationSettingsDtos {

    private IntegrationSettingsDtos() {
    }

    public record SettingsResponse(
        boolean enabled,
        boolean hasApiKey,
        String apiKeyPrefix,
        LocalDateTime apiKeyCreatedAt,
        String whatsappPhoneNumberId
    ) {
    }

    public record UpdateSettingsRequest(
        @NotNull Boolean enabled,
        @Pattern(regexp = "^\\d{5,40}$", message = "El Phone Number ID de WhatsApp solo tiene dígitos")
        String whatsappPhoneNumberId
    ) {
    }

    /** La key en claro solo se devuelve una vez, al generarla. */
    public record ApiKeyResponse(String apiKey, String apiKeyPrefix, LocalDateTime createdAt) {
    }
}
