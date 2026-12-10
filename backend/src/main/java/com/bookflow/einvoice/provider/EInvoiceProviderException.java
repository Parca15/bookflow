package com.bookflow.einvoice.provider;

/** El proveedor no respondió o respondió algo inesperado (no es un rechazo de la DIAN). */
public class EInvoiceProviderException extends RuntimeException {

    public EInvoiceProviderException(String message) {
        super(message);
    }

    public EInvoiceProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
