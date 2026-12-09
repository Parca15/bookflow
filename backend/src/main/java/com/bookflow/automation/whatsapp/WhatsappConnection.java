package com.bookflow.automation.whatsapp;

/**
 * Estado de la sesión de WhatsApp de una empresa.
 *
 * @param state       CONNECTED, CONNECTING o DISCONNECTED
 * @param qrBase64    imagen del QR (data URL) mientras se está vinculando
 * @param pairingCode código para vincular sin cámara, si el proveedor lo da
 * @param number      número vinculado (solo dígitos) cuando está conectado
 */
public record WhatsappConnection(
    WhatsappStatus state,
    String qrBase64,
    String pairingCode,
    String number
) {
    public static WhatsappConnection of(WhatsappStatus state) {
        return new WhatsappConnection(state, null, null, null);
    }
}
