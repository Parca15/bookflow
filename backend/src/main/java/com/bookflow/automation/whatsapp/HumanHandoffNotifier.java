package com.bookflow.automation.whatsapp;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.service.PhoneNumbers;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.settings.entity.CompanyProfile;
import com.bookflow.settings.repository.CompanyProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Cuando un cliente pide un asesor, le avisa al negocio por WhatsApp al número de contacto
 * de "Configuración del negocio" (o al teléfono de la empresa si no hay uno).
 */
@Component
@RequiredArgsConstructor
public class HumanHandoffNotifier {

    private final CompanyIntegrationRepository integrationRepository;
    private final CompanyProfileRepository profileRepository;
    private final CompanyRepository companyRepository;
    private final WhatsappNotifier notifier;
    private final AutomationProperties properties;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onHandoff(HumanHandoffRequested event) {
        integrationRepository.findByCompanyId(event.companyId())
            .filter(ci -> ci.getWhatsappProvider() != WhatsappProviderType.NONE && ci.getWhatsappInstance() != null)
            .ifPresent(integration -> {
                String target = PhoneNumbers.toWhatsapp(businessNumber(event.companyId()),
                    properties.getDefaultCountryCode());
                if (target == null || target.equals(event.phone())) {
                    return;
                }
                notifier.send(integration, target, WhatsappMessages.handoffRequested(event.name(), event.phone()));
            });
    }

    private String businessNumber(Long companyId) {
        String contact = profileRepository.findById(companyId)
            .map(CompanyProfile::getWhatsappNumber)
            .orElse(null);
        if (contact != null && !contact.isBlank()) {
            return contact;
        }
        return companyRepository.findById(companyId).map(c -> c.getPhone()).orElse(null);
    }
}
