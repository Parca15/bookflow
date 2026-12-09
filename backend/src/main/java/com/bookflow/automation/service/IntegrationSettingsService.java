package com.bookflow.automation.service;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.automation.dto.IntegrationSettingsDtos.*;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.security.ApiKeys;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.repository.CompanyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class IntegrationSettingsService {

    private final CompanyIntegrationRepository repository;
    private final CompanyRepository companyRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public SettingsResponse get(Long companyId) {
        requireOwnCompany(companyId);
        return repository.findByCompanyId(companyId)
            .map(IntegrationSettingsService::toResponse)
            .orElse(new SettingsResponse(false, false, null, null, null));
    }

    public SettingsResponse update(Long companyId, UpdateSettingsRequest request) {
        requireOwnCompany(companyId);
        CompanyIntegration integration = findOrCreate(companyId);
        integration.setEnabled(request.enabled());
        String phoneId = request.whatsappPhoneNumberId();
        integration.setWhatsappPhoneNumberId(phoneId == null || phoneId.isBlank() ? null : phoneId.trim());
        return toResponse(repository.save(integration));
    }

    /** Genera una key nueva; la anterior deja de funcionar de inmediato. */
    public ApiKeyResponse rotateApiKey(Long companyId) {
        requireOwnCompany(companyId);
        CompanyIntegration integration = findOrCreate(companyId);
        String apiKey = ApiKeys.generate();
        integration.setApiKeyHash(ApiKeys.hash(apiKey));
        integration.setApiKeyPrefix(ApiKeys.visiblePrefix(apiKey));
        integration.setApiKeyCreatedAt(LocalDateTime.now());
        repository.save(integration);
        return new ApiKeyResponse(apiKey, integration.getApiKeyPrefix(), integration.getApiKeyCreatedAt());
    }

    public void revokeApiKey(Long companyId) {
        requireOwnCompany(companyId);
        repository.findByCompanyId(companyId).ifPresent(integration -> {
            integration.setApiKeyHash(null);
            integration.setApiKeyPrefix(null);
            integration.setApiKeyCreatedAt(null);
        });
    }

    private CompanyIntegration findOrCreate(Long companyId) {
        return repository.findByCompanyId(companyId).orElseGet(() -> {
            CompanyIntegration integration = new CompanyIntegration();
            integration.setCompany(companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "No se encontró la empresa con id: " + companyId
                )));
            return integration;
        });
    }

    /**
     * TenantFilter no revisa las rutas /api/v1/companies/**, así que se valida aquí:
     * un usuario con empresa solo puede tocar la integración de su empresa.
     */
    private void requireOwnCompany(Long companyId) {
        User user = currentUserService.getCurrentUser();
        if (user.getCompany() != null && !companyId.equals(user.getCompany().getId())) {
            throw new ResourceNotFoundException("No se encontró la empresa con id: " + companyId);
        }
    }

    private static SettingsResponse toResponse(CompanyIntegration integration) {
        return new SettingsResponse(
            integration.isEnabled(),
            integration.getApiKeyHash() != null,
            integration.getApiKeyPrefix(),
            integration.getApiKeyCreatedAt(),
            integration.getWhatsappPhoneNumberId()
        );
    }
}
