package com.bookflow.automation.whatsapp;

/** Falla al hablar con el servidor de WhatsApp (caído, sin sesión, número inválido...). */
public class WhatsappProviderException extends RuntimeException {

    public WhatsappProviderException(String message) {
        super(message);
    }

    public WhatsappProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
