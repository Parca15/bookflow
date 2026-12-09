package com.bookflow.automation.whatsapp;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Devuelve la implementación de {@link WhatsappProvider} según el tipo guardado por empresa. */
@Component
public class WhatsappProviders {

    private final Map<WhatsappProviderType, WhatsappProvider> byType = new EnumMap<>(WhatsappProviderType.class);
    private final WhatsappProperties properties;

    public WhatsappProviders(List<WhatsappProvider> providers, WhatsappProperties properties) {
        providers.forEach(p -> byType.put(p.type(), p));
        this.properties = properties;
    }

    public Optional<WhatsappProvider> get(WhatsappProviderType type) {
        return Optional.ofNullable(byType.get(type));
    }

    /** Proveedor configurado para empresas nuevas ({@code whatsapp.provider}). */
    public WhatsappProvider defaultProvider() {
        WhatsappProviderType type;
        try {
            type = WhatsappProviderType.valueOf(properties.getProvider().trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            type = WhatsappProviderType.EVOLUTION;
        }
        WhatsappProvider provider = byType.get(type);
        if (provider == null) {
            throw new WhatsappProviderException("Proveedor de WhatsApp no soportado: " + properties.getProvider());
        }
        return provider;
    }
}
