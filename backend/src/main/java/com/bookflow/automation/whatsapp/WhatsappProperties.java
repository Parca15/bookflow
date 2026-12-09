package com.bookflow.automation.whatsapp;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuración global del proveedor de WhatsApp ({@code whatsapp.*}). */
@Getter
@Setter
@ConfigurationProperties(prefix = "whatsapp")
public class WhatsappProperties {

    /** Proveedor activo. Hoy solo "evolution"; el resto del código usa {@link WhatsappProvider}. */
    private String provider = "evolution";

    /** Token secreto que Evolution manda en la URL del webhook de mensajes entrantes. */
    private String webhookToken = "";

    /** Pausa entre recordatorios seguidos, para no parecer envío masivo (riesgo de bloqueo). */
    private long sendDelayMs = 1500;

    private Evolution evolution = new Evolution();

    @Getter
    @Setter
    public static class Evolution {
        /** URL base de Evolution API, p. ej. https://wa.midominio.com. */
        private String url = "";
        /** AUTHENTICATION_API_KEY global de Evolution. */
        private String apiKey = "";
        /** Las instancias se llaman {prefix}-{companyId}. */
        private String instancePrefix = "bookflow";
    }
}
