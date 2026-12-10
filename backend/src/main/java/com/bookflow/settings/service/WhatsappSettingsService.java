package com.bookflow.settings.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.service.PhoneNumbers;
import com.bookflow.automation.whatsapp.*;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.settings.dto.SettingsDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Vincular WhatsApp por QR y elegir qué avisos se envían. Todo sobre la empresa del usuario. */
@Service
@RequiredArgsConstructor
@Transactional
public class WhatsappSettingsService {

    private final CurrentCompanyResolver companyResolver;
    private final CompanyIntegrationRepository integrationRepository;
    private final CompanyRepository companyRepository;
    private final WhatsappProviders providers;
    private final WhatsappProperties whatsappProperties;
    private final AutomationProperties automationProperties;

    @Transactional(readOnly = true)
    public WhatsappSettingsResponse get() {
        Long companyId = companyResolver.currentCompanyId();
        return toResponse(integrationRepository.findByCompanyId(companyId).orElseGet(CompanyIntegration::new));
    }

    public WhatsappSettingsResponse update(UpdateWhatsappSettingsRequest request) {
        CompanyIntegration integration = findOrCreate(companyResolver.currentCompanyId());
        integration.setWhatsappEnabled(request.enabled());
        integration.setNotifyCreated(request.notifyCreated());
        integration.setNotifyRescheduled(request.notifyRescheduled());
        integration.setNotifyCancelled(request.notifyCancelled());
        integration.setNotifyEmployee(request.notifyEmployee());
        integration.setRemindClient(request.remindClient());
        integration.setRemindEmployee(request.remindEmployee());
        integration.setReminderHoursBefore(request.reminderHoursBefore());
        integration.setBotEnabled(request.botEnabled());
        integration.setAskRating(request.askRating());
        integration.setAfterHoursNotice(request.afterHoursNotice());
        return toResponse(integrationRepository.save(integration));
    }

    /** Crea la sesión en el proveedor (si no existe) y devuelve el QR para escanear. */
    public WhatsappConnectionResponse connect() {
        Long companyId = companyResolver.currentCompanyId();
        CompanyIntegration integration = findOrCreate(companyId);
        WhatsappProvider provider = providerFor(integration);

        if (integration.getWhatsappInstance() == null || integration.getWhatsappProvider() != provider.type()) {
            integration.setWhatsappProvider(provider.type());
            integration.setWhatsappInstance(provider.instanceName(companyId));
        }
        // Quien vincula su número quiere usarlo: se encienden los avisos.
        integration.setWhatsappEnabled(true);

        WhatsappConnection connection = call(() -> provider.connect(integration.getWhatsappInstance()));
        apply(integration, connection);
        integrationRepository.save(integration);
        return toConnectionResponse(connection, integration);
    }

    /** Pregunta al proveedor el estado real (la pantalla lo consulta mientras se muestra el QR). */
    public WhatsappConnectionResponse status() {
        CompanyIntegration integration = integrationRepository
            .findByCompanyId(companyResolver.currentCompanyId())
            .orElse(null);
        if (integration == null || integration.getWhatsappInstance() == null) {
            return new WhatsappConnectionResponse(WhatsappStatus.DISCONNECTED, null, null, null);
        }
        WhatsappProvider provider = providerFor(integration);
        WhatsappConnection connection = call(() -> provider.status(integration.getWhatsappInstance()));
        apply(integration, connection);
        return toConnectionResponse(connection, integration);
    }

    public WhatsappConnectionResponse disconnect() {
        CompanyIntegration integration = integrationRepository
            .findByCompanyId(companyResolver.currentCompanyId())
            .orElse(null);
        if (integration != null && integration.getWhatsappInstance() != null) {
            WhatsappProvider provider = providerFor(integration);
            call(() -> {
                provider.disconnect(integration.getWhatsappInstance());
                return null;
            });
            integration.setWhatsappStatus(WhatsappStatus.DISCONNECTED);
            integration.setWhatsappConnectedNumber(null);
        }
        return new WhatsappConnectionResponse(WhatsappStatus.DISCONNECTED, null, null, null);
    }

    public void sendTest(TestMessageRequest request) {
        Company company = companyRepository.findById(companyResolver.currentCompanyId())
            .orElseThrow(() -> new BusinessException("No se encontró el negocio."));
        CompanyIntegration integration = integrationRepository.findByCompanyId(company.getId())
            .filter(ci -> ci.getWhatsappInstance() != null)
            .orElseThrow(() -> new BusinessException("Primero vincula WhatsApp escaneando el código QR."));
        String number = PhoneNumbers.toWhatsapp(request.phone(), automationProperties.getDefaultCountryCode());
        if (number == null) {
            throw new BusinessException("El número no es válido.");
        }
        WhatsappProvider provider = providerFor(integration);
        call(() -> {
            provider.sendText(integration.getWhatsappInstance(), number, WhatsappMessages.test(company.getBusinessName()));
            return null;
        });
    }

    // ------------------------------------------------------------------ helpers

    private WhatsappProvider providerFor(CompanyIntegration integration) {
        WhatsappProvider provider = integration.getWhatsappProvider() == WhatsappProviderType.NONE
            ? providers.defaultProvider()
            : providers.get(integration.getWhatsappProvider()).orElseGet(providers::defaultProvider);
        if (!provider.configured()) {
            throw new BusinessException(
                "El servidor de WhatsApp aún no está configurado. Pide al administrador del sistema "
                    + "que configure EVOLUTION_API_URL y EVOLUTION_API_KEY."
            );
        }
        return provider;
    }

    private static void apply(CompanyIntegration integration, WhatsappConnection connection) {
        integration.setWhatsappStatus(connection.state());
        if (connection.state() == WhatsappStatus.CONNECTED) {
            if (connection.number() != null) {
                integration.setWhatsappConnectedNumber(connection.number());
            }
        } else if (connection.state() == WhatsappStatus.DISCONNECTED) {
            integration.setWhatsappConnectedNumber(null);
        }
    }

    private CompanyIntegration findOrCreate(Long companyId) {
        return integrationRepository.findByCompanyId(companyId).orElseGet(() -> {
            CompanyIntegration integration = new CompanyIntegration();
            integration.setCompany(companyRepository.getReferenceById(companyId));
            return integration;
        });
    }

    private WhatsappSettingsResponse toResponse(CompanyIntegration ci) {
        return new WhatsappSettingsResponse(
            providers.get(WhatsappProviderType.EVOLUTION).map(WhatsappProvider::configured).orElse(false),
            whatsappProperties.getWebhookToken() != null && !whatsappProperties.getWebhookToken().isBlank(),
            ci.getWhatsappProvider(),
            ci.getWhatsappStatus(),
            ci.getWhatsappConnectedNumber(),
            ci.isWhatsappEnabled(),
            ci.isNotifyCreated(),
            ci.isNotifyRescheduled(),
            ci.isNotifyCancelled(),
            ci.isNotifyEmployee(),
            ci.isRemindClient(),
            ci.isRemindEmployee(),
            ci.getReminderHoursBefore(),
            ci.isBotEnabled(),
            ci.isAskRating(),
            ci.isAfterHoursNotice()
        );
    }

    private static WhatsappConnectionResponse toConnectionResponse(
        WhatsappConnection connection,
        CompanyIntegration integration
    ) {
        return new WhatsappConnectionResponse(
            connection.state(),
            connection.qrBase64(),
            connection.pairingCode(),
            integration.getWhatsappConnectedNumber()
        );
    }

    private static <T> T call(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (WhatsappProviderException e) {
            throw new BusinessException(e.getMessage());
        }
    }
}
