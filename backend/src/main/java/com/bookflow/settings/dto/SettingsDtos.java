package com.bookflow.settings.dto;

import com.bookflow.automation.whatsapp.WhatsappProviderType;
import com.bookflow.automation.whatsapp.WhatsappStatus;
import jakarta.validation.constraints.*;

/** DTOs de "Configuración del negocio". */
public final class SettingsDtos {

    /** ~300 KB de imagen en base64. */
    public static final int MAX_LOGO_LENGTH = 400_000;

    private SettingsDtos() {
    }

    public record BusinessSettingsResponse(
        Long companyId,
        String businessName,
        String documentType,
        String documentNumber,
        String email,
        String phone,
        String whatsappNumber,
        String address,
        String businessHours,
        String description,
        String logoDataUrl,
        String depositInstructions,
        int depositCancelHours
    ) {
    }

    public record UpdateBusinessSettingsRequest(
        @NotBlank(message = "El nombre del negocio es obligatorio")
        @Size(max = 150) String businessName,
        @Email(message = "El correo no es válido") @Size(max = 120) String email,
        @Size(max = 30) @Pattern(regexp = "^[+0-9 ()-]*$", message = "El teléfono solo puede tener números")
        String phone,
        @Size(max = 30) @Pattern(regexp = "^[+0-9 ()-]*$", message = "El WhatsApp solo puede tener números")
        String whatsappNumber,
        @Size(max = 250) String address,
        @Size(max = 500) String businessHours,
        @Size(max = 500) String description,
        @Size(max = MAX_LOGO_LENGTH, message = "El logo es muy pesado (máximo 300 KB)")
        @Pattern(regexp = "^(data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+)?$",
            message = "El logo debe ser una imagen PNG, JPG o WEBP")
        String logoDataUrl,
        @Size(max = 500, message = "Los datos de pago del abono pueden tener máximo 500 caracteres")
        String depositInstructions,
        @Min(value = 0, message = "Las horas para pagar el abono no pueden ser negativas")
        @Max(value = 72, message = "Las horas para pagar el abono pueden ser máximo 72")
        Integer depositCancelHours
    ) {
    }

    public record WhatsappSettingsResponse(
        boolean serverConfigured,
        boolean inboundConfigured,
        WhatsappProviderType provider,
        WhatsappStatus status,
        String connectedNumber,
        boolean enabled,
        boolean notifyCreated,
        boolean notifyRescheduled,
        boolean notifyCancelled,
        boolean notifyEmployee,
        boolean remindClient,
        boolean remindEmployee,
        int reminderHoursBefore,
        boolean botEnabled,
        boolean askRating,
        boolean afterHoursNotice
    ) {
    }

    public record UpdateWhatsappSettingsRequest(
        boolean enabled,
        boolean notifyCreated,
        boolean notifyRescheduled,
        boolean notifyCancelled,
        boolean notifyEmployee,
        boolean remindClient,
        boolean remindEmployee,
        @Min(value = 1, message = "Mínimo 1 hora") @Max(value = 72, message = "Máximo 72 horas")
        int reminderHoursBefore,
        boolean botEnabled,
        boolean askRating,
        boolean afterHoursNotice
    ) {
    }

    public record WhatsappConnectionResponse(
        WhatsappStatus status,
        String qrBase64,
        String pairingCode,
        String connectedNumber
    ) {
    }

    public record TestMessageRequest(
        @NotBlank(message = "Escribe el número de destino")
        @Size(max = 30) @Pattern(regexp = "^[+0-9 ()-]*$", message = "El número solo puede tener dígitos")
        String phone
    ) {
    }
}
