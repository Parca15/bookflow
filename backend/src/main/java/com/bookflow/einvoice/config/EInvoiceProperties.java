package com.bookflow.einvoice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración global de facturación electrónica ({@code einvoice.*}). Las credenciales
 * son de la cuenta de Bookflow en el proveedor y llegan por variables de entorno.
 * Lo propio de cada negocio (resolución, prefijo, IVA) está en {@code company_einvoice_settings}.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "einvoice")
public class EInvoiceProperties {

    /** Proveedor activo: "matias" o "none". */
    private String provider = "matias";

    /** Datos del fabricante del software, obligatorios en el POS electrónico. */
    private String softwareOwner = "";
    private String softwareCompany = "";
    private String softwareName = "Bookflow";

    private Matias matias = new Matias();

    @Getter
    @Setter
    public static class Matias {
        /** URL base, p. ej. https://sandbox-api.matias-api.com/api/ubl2.1 (sandbox). */
        private String url = "";
        /** Token de acceso personal (PAT) de la cuenta "casa de software" de Bookflow. */
        private String token = "";
        /** type_document_id de MATIAS para la factura electrónica de venta. */
        private int invoiceTypeId = 7;
        /** type_document_id de MATIAS para el POS electrónico. */
        private int posTypeId = 20;
        private int connectTimeoutSeconds = 5;
        private int readTimeoutSeconds = 40;
    }
}
