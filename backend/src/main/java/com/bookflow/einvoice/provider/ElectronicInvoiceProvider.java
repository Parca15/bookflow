package com.bookflow.einvoice.provider;

/**
 * Proveedor de facturación electrónica (proveedor tecnológico o API intermediaria).
 * El resto de Bookflow solo conoce esta interfaz, así se puede cambiar de proveedor
 * sin tocar facturas ni pantallas.
 */
public interface ElectronicInvoiceProvider {

    EInvoiceProviderType type();

    /** true si el servidor tiene las credenciales globales del proveedor. */
    boolean configured();

    /** true si el proveedor necesita un identificador de cuenta por negocio. */
    boolean requiresAccountId();

    /** true si el proveedor puede emitir este tipo de documento. */
    boolean supports(EInvoiceDocumentKind kind);

    /**
     * Envía el documento a la DIAN a través del proveedor.
     *
     * @return el resultado de la DIAN (aceptado o rechazado)
     * @throws EInvoiceProviderException si no hubo una respuesta válida
     */
    ElectronicInvoiceResult issue(ElectronicDocument document);
}
