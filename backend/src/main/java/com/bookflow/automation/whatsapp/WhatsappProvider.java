package com.bookflow.automation.whatsapp;

/**
 * Proveedor de WhatsApp. Hoy la implementación es Evolution API; para cambiar a WAHA
 * o a la Cloud API oficial basta con otra implementación de esta interfaz.
 */
public interface WhatsappProvider {

    WhatsappProviderType type();

    /** true si el servidor del proveedor está configurado (URL y credenciales). */
    boolean configured();

    /** Nombre de la sesión/instancia de una empresa en el proveedor. */
    String instanceName(Long companyId);

    /** Crea la sesión si no existe y devuelve el QR para vincular el teléfono. */
    WhatsappConnection connect(String instance);

    WhatsappConnection status(String instance);

    /** Cierra la sesión de WhatsApp (el teléfono queda desvinculado). */
    void disconnect(String instance);

    /** Envía un texto. {@code number} solo dígitos con indicativo de país. */
    void sendText(String instance, String number, String text);
}
