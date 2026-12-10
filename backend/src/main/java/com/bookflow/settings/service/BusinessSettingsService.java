package com.bookflow.settings.service;

import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.settings.dto.SettingsDtos.BusinessSettingsResponse;
import com.bookflow.settings.dto.SettingsDtos.UpdateBusinessSettingsRequest;
import com.bookflow.settings.entity.CompanyProfile;
import com.bookflow.settings.repository.CompanyProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class BusinessSettingsService {

    private final CurrentCompanyResolver companyResolver;
    private final CompanyRepository companyRepository;
    private final CompanyProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public BusinessSettingsResponse get() {
        Company company = load(companyResolver.currentCompanyId());
        return toResponse(company, profileRepository.findById(company.getId()).orElse(null));
    }

    public BusinessSettingsResponse update(UpdateBusinessSettingsRequest request) {
        Company company = load(companyResolver.currentCompanyId());
        company.setBusinessName(request.businessName().trim());
        company.setEmail(blankToNull(request.email()));
        company.setPhone(blankToNull(request.phone()));
        company.setAddress(blankToNull(request.address()));

        CompanyProfile profile = profileRepository.findById(company.getId()).orElseGet(() -> {
            CompanyProfile p = new CompanyProfile();
            p.setCompany(company);
            return p;
        });
        profile.setWhatsappNumber(blankToNull(request.whatsappNumber()));
        profile.setBusinessHours(blankToNull(request.businessHours()));
        profile.setDescription(blankToNull(request.description()));
        profile.setLogoDataUrl(blankToNull(request.logoDataUrl()));
        profile.setDepositInstructions(blankToNull(request.depositInstructions()));
        if (request.depositCancelHours() != null) {
            profile.setDepositCancelHours(request.depositCancelHours());
        }
        profileRepository.save(profile);

        return toResponse(company, profile);
    }

    private Company load(Long companyId) {
        return companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró el negocio."));
    }

    private static BusinessSettingsResponse toResponse(Company company, CompanyProfile profile) {
        return new BusinessSettingsResponse(
            company.getId(),
            company.getBusinessName(),
            company.getDocumentType() == null ? null : company.getDocumentType().name(),
            company.getDocumentNumber(),
            company.getEmail(),
            company.getPhone(),
            profile == null ? null : profile.getWhatsappNumber(),
            company.getAddress(),
            profile == null ? null : profile.getBusinessHours(),
            profile == null ? null : profile.getDescription(),
            profile == null ? null : profile.getLogoDataUrl(),
            profile == null ? null : profile.getDepositInstructions(),
            profile == null ? CompanyProfile.DEFAULT_DEPOSIT_CANCEL_HOURS : profile.getDepositCancelHours()
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
