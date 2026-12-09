package com.bookflow.einvoice.service;

import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.EInvoiceSettingsResponse;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.EInvoiceStatusResponse;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.UpdateEInvoiceSettingsRequest;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.EInvoiceProviderType;
import com.bookflow.einvoice.provider.EInvoiceProviders;
import com.bookflow.einvoice.provider.ElectronicInvoiceProvider;
import com.bookflow.einvoice.repository.CompanyEInvoiceSettingsRepository;
import com.bookflow.settings.service.CurrentCompanyResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

/** Facturación electrónica de la empresa del usuario que inició sesión. */
@Service
@RequiredArgsConstructor
@Transactional
public class EInvoiceSettingsService {

    private final CurrentCompanyResolver companyResolver;
    private final CompanyEInvoiceSettingsRepository repository;
    private final CompanyRepository companyRepository;
    private final EInvoiceProviders providers;

    @Transactional(readOnly = true)
    public EInvoiceSettingsResponse get() {
        Long companyId = companyResolver.currentCompanyId();
        CompanyEInvoiceSettings settings = repository.findById(companyId).orElseGet(CompanyEInvoiceSettings::new);
        return toResponse(settings, companyRepository.findById(companyId).orElse(null));
    }

    /** Para cualquier usuario del negocio: si la facturación electrónica está encendida y lista. */
    @Transactional(readOnly = true)
    public EInvoiceStatusResponse status() {
        Long companyId = companyResolver.currentCompanyId();
        return repository.findById(companyId)
            .map(s -> new EInvoiceStatusResponse(
                s.isEnabled(),
                s.isEnabled() && providers.active().map(ElectronicInvoiceProvider::configured).orElse(false),
                s.getDocumentKind()))
            .orElseGet(() -> new EInvoiceStatusResponse(false, false, null));
    }

    public EInvoiceSettingsResponse update(UpdateEInvoiceSettingsRequest request) {
        Long companyId = companyResolver.currentCompanyId();
        Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new BusinessException("No se encontró el negocio."));
        CompanyEInvoiceSettings settings = repository.findById(companyId).orElseGet(() -> {
            CompanyEInvoiceSettings s = new CompanyEInvoiceSettings();
            s.setCompany(company);
            return s;
        });

        if (request.rangeFrom() != null && request.rangeTo() != null && request.rangeFrom() > request.rangeTo()) {
            throw new BusinessException("El rango de numeración está al revés: «desde» debe ser menor que «hasta».");
        }
        if (request.nextNumber() != null && request.rangeTo() != null && request.nextNumber() > request.rangeTo()) {
            throw new BusinessException("El siguiente número está por fuera del rango autorizado.");
        }
        if (request.nextNumber() != null && request.rangeFrom() != null && request.nextNumber() < request.rangeFrom()) {
            throw new BusinessException("El siguiente número está por debajo del rango autorizado.");
        }
        if (request.enabled()) {
            requireForEnabling(request, company);
        }

        settings.setEnabled(request.enabled());
        settings.setDocumentKind(request.documentKind());
        settings.setProviderAccountId(blankToNull(request.providerAccountId()));
        settings.setResolutionNumber(blankToNull(request.resolutionNumber()));
        settings.setPrefix(blankToNull(request.prefix() == null ? null : request.prefix().toUpperCase()));
        settings.setRangeFrom(request.rangeFrom());
        settings.setRangeTo(request.rangeTo());
        settings.setNextNumber(request.nextNumber() != null ? request.nextNumber() : request.rangeFrom());
        settings.setResolutionValidTo(request.resolutionValidTo());
        settings.setVatResponsible(request.vatResponsible());
        settings.setVatRate(request.vatRate() != null ? request.vatRate() : new BigDecimal("19.00"));
        settings.setSendEmail(request.sendEmail());
        settings.setPosTerminal(blankToNull(request.posTerminal()));
        settings.setProvider(providers.active().map(ElectronicInvoiceProvider::type).orElse(EInvoiceProviderType.NONE));
        return toResponse(repository.save(settings), company);
    }

    private void requireForEnabling(UpdateEInvoiceSettingsRequest r, Company company) {
        if (company.getDocumentNumber() == null || company.getDocumentNumber().isBlank()) {
            throw new BusinessException("Para facturar electrónicamente el negocio necesita su NIT o cédula registrado.");
        }
        Optional<ElectronicInvoiceProvider> provider = providers.active();
        if (provider.map(ElectronicInvoiceProvider::requiresAccountId).orElse(false)
            && blankToNull(r.providerAccountId()) == null) {
            throw new BusinessException("Falta el identificador del negocio en el proveedor de facturación.");
        }
        if (blankToNull(r.resolutionNumber()) == null) {
            throw new BusinessException("Escribe el número de la resolución de numeración de la DIAN.");
        }
        if (r.rangeFrom() == null || r.rangeTo() == null) {
            throw new BusinessException("Escribe el rango autorizado (desde y hasta) de la resolución.");
        }
    }

    private EInvoiceSettingsResponse toResponse(CompanyEInvoiceSettings s, Company company) {
        Optional<ElectronicInvoiceProvider> provider = providers.active();
        return new EInvoiceSettingsResponse(
            provider.map(ElectronicInvoiceProvider::type).orElse(EInvoiceProviderType.NONE),
            provider.map(ElectronicInvoiceProvider::configured).orElse(false),
            provider.map(ElectronicInvoiceProvider::requiresAccountId).orElse(false),
            s.isEnabled(),
            s.getDocumentKind(),
            s.getProviderAccountId(),
            s.getResolutionNumber(),
            s.getPrefix(),
            s.getRangeFrom(),
            s.getRangeTo(),
            s.getNextNumber(),
            s.getResolutionValidTo(),
            s.isVatResponsible(),
            s.getVatRate(),
            s.isSendEmail(),
            s.getPosTerminal(),
            company != null && company.getDocumentType() != null ? company.getDocumentType().name() : null,
            company != null ? company.getDocumentNumber() : null
        );
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
