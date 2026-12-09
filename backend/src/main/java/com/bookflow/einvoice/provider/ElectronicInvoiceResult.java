package com.bookflow.einvoice.provider;

/**
 * Respuesta del proveedor.
 *
 * @param status      {@link EInvoiceStatus#ACCEPTED} o {@link EInvoiceStatus#REJECTED}
 * @param documentKey CUFE (factura) o CUDE (POS)
 * @param qr          contenido o URL del QR que va impreso
 * @param pdfUrl      representación gráfica, si el proveedor la genera
 * @param message     explicación de la DIAN, sobre todo cuando rechaza
 */
public record ElectronicInvoiceResult(
    EInvoiceStatus status,
    String documentKey,
    String qr,
    String pdfUrl,
    String message
) {
}
