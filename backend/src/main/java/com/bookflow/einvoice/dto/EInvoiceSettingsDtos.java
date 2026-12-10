package com.bookflow.einvoice.dto;

import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.EInvoiceProviderType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** DTOs de la sección "Facturación electrónica" de Configuración del negocio. */
public final class EInvoiceSettingsDtos {

    private EInvoiceSettingsDtos() {
    }

    /**
     * @param serverProvider      proveedor activo en el servidor (NONE si no hay)
     * @param serverConfigured    true si el servidor tiene las credenciales del proveedor
     * @param requiresAccountId   true si el negocio debe tener un id de cuenta en el proveedor
     */
    public record EInvoiceSettingsResponse(
        EInvoiceProviderType serverProvider,
        boolean serverConfigured,
        boolean requiresAccountId,
        boolean enabled,
        EInvoiceDocumentKind documentKind,
        String providerAccountId,
        String resolutionNumber,
        String prefix,
        Long rangeFrom,
        Long rangeTo,
        Long nextNumber,
        LocalDate resolutionValidTo,
        boolean vatResponsible,
        BigDecimal vatRate,
        boolean sendEmail,
        String posTerminal,
        String companyDocumentType,
        String companyDocumentNumber
    ) {
    }

    public record UpdateEInvoiceSettingsRequest(
        boolean enabled,
        @NotNull(message = "Elige el tipo de documento") EInvoiceDocumentKind documentKind,
        @Size(max = 80) @Pattern(regexp = "^[A-Za-z0-9-]*$", message = "El identificador solo puede tener letras, números y guiones")
        String providerAccountId,
        @Size(max = 40) @Pattern(regexp = "^[0-9]*$", message = "La resolución solo tiene números")
        String resolutionNumber,
        @Size(max = 10) @Pattern(regexp = "^[A-Za-z0-9]*$", message = "El prefijo solo puede tener letras y números")
        String prefix,
        @PositiveOrZero(message = "El rango no puede ser negativo") Long rangeFrom,
        @PositiveOrZero(message = "El rango no puede ser negativo") Long rangeTo,
        @PositiveOrZero(message = "El consecutivo no puede ser negativo") Long nextNumber,
        LocalDate resolutionValidTo,
        boolean vatResponsible,
        @DecimalMin(value = "0", message = "El IVA no puede ser negativo")
        @DecimalMax(value = "100", message = "El IVA no puede pasar de 100 %")
        BigDecimal vatRate,
        boolean sendEmail,
        @Size(max = 40) String posTerminal
    ) {
    }

    /** Lo mínimo que necesita la caja para mostrar el botón «Enviar a la DIAN». */
    public record EInvoiceStatusResponse(boolean enabled, boolean ready, EInvoiceDocumentKind documentKind) {
    }
}
