package com.bookflow.einvoice.provider;

/**
 * Tipo de documento que emite el negocio. La Resolución DIAN 165 de 2023 permite usar el
 * documento equivalente POS electrónico (CUDE) o facturar electrónicamente todas las ventas (CUFE).
 */
public enum EInvoiceDocumentKind {
    /** Factura electrónica de venta. */
    INVOICE,
    /** Documento equivalente electrónico del tiquete de máquina registradora con sistema POS. */
    POS
}
