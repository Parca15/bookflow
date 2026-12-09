package com.bookflow.automation.security;

/** Identidad de una llamada hecha por n8n con la API key de una empresa. */
public record IntegrationPrincipal(Long companyId) {

    @Override
    public String toString() {
        return "integration:company:" + companyId;
    }
}
