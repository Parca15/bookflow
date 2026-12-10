package com.bookflow.einvoice.provider;

import com.bookflow.einvoice.config.EInvoiceProperties;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Devuelve la implementación de {@link ElectronicInvoiceProvider} según el tipo. */
@Component
public class EInvoiceProviders {

    private final Map<EInvoiceProviderType, ElectronicInvoiceProvider> byType =
        new EnumMap<>(EInvoiceProviderType.class);
    private final EInvoiceProperties properties;

    public EInvoiceProviders(List<ElectronicInvoiceProvider> providers, EInvoiceProperties properties) {
        providers.forEach(p -> byType.put(p.type(), p));
        this.properties = properties;
    }

    public Optional<ElectronicInvoiceProvider> get(EInvoiceProviderType type) {
        return Optional.ofNullable(byType.get(type));
    }

    /** Proveedor activo del servidor ({@code einvoice.provider}); vacío si no hay ninguno. */
    public Optional<ElectronicInvoiceProvider> active() {
        EInvoiceProviderType type;
        try {
            type = EInvoiceProviderType.valueOf(properties.getProvider().trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
        return get(type);
    }
}
