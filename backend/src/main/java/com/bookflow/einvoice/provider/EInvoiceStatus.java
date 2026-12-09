package com.bookflow.einvoice.provider;

/** Estado de la factura frente a la DIAN. */
public enum EInvoiceStatus {
    /** Nunca se ha enviado. */
    NOT_SENT,
    /** La DIAN la validó: tiene CUFE/CUDE y es válida fiscalmente. */
    ACCEPTED,
    /** La DIAN la rechazó (datos inválidos). Se puede corregir y reenviar con el mismo número. */
    REJECTED,
    /** No hubo respuesta clara (red, proveedor caído). Se puede reintentar con el mismo número. */
    ERROR
}
