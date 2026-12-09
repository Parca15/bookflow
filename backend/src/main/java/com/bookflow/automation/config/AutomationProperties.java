package com.bookflow.automation.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

/**
 * Configuración global de la integración con n8n ({@code automation.*}).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "automation")
public class AutomationProperties {

    /** URL del webhook de n8n que recibe los eventos de citas. Vacía = no se envía nada. */
    private String webhookUrl = "";

    /** Secreto compartido que viaja en la cabecera X-Bookflow-Token. */
    private String webhookSecret = "";

    /** Zona horaria del negocio, usada para "hoy" y para los recordatorios. */
    private String timezone = "America/Bogota";

    /** Indicativo de país que se antepone a teléfonos locales de 10 dígitos. */
    private String defaultCountryCode = "57";

    /** Cuántas horas antes de la cita se envía el recordatorio. */
    private int reminderHoursBefore = 24;

    /** Cada cuánto se buscan recordatorios pendientes (ms). */
    private long reminderCheckIntervalMs = 15 * 60 * 1000L;

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public boolean webhookConfigured() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }
}
