package com.bookflow.promotion.service.impl;

import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.promotion.dto.request.CreatePromotionRequest;
import com.bookflow.promotion.dto.request.UpdatePromotionRequest;
import com.bookflow.promotion.dto.response.PromotionResponse;
import com.bookflow.promotion.entity.DiscountType;
import com.bookflow.promotion.entity.Promotion;
import com.bookflow.promotion.entity.PromotionType;
import com.bookflow.promotion.entity.PromotionStatus;
import com.bookflow.promotion.mapper.PromotionMapper;
import com.bookflow.promotion.repository.PromotionRepository;
import com.bookflow.promotion.service.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class PromotionServiceImpl implements PromotionService {

    private final PromotionRepository promotionRepository;
    private final CompanyRepository companyRepository;
    private final CatalogRepository catalogRepository;
    private final PromotionMapper promotionMapper;

    @Override
    public PromotionResponse create(Long companyId, CreatePromotionRequest request) {
        Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la empresa con id: " + companyId));

        if (request.getCode() != null
            && promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(companyId, request.getCode().trim()).isPresent()) {
            throw new ResourceAlreadyExistsException("Ya existe una promoción con ese código.");
        }

        Promotion promotion = new Promotion();
        promotion.setCompany(company);
        promotion.setName(request.getName());
        promotion.setDescription(request.getDescription());
        promotion.setType(request.getType());
        promotion.setDiscountType(request.getDiscountType());
        promotion.setDiscountValue(request.getDiscountValue());
        promotion.setCode(normalizeCode(request.getCode()));
        promotion.setStartDate(request.getStartDate());
        promotion.setEndDate(request.getEndDate());
        promotion.setMinPurchase(request.getMinPurchase());
        promotion.setMaxUses(request.getMaxUses());
        promotion.setUsedCount(0);
        promotion.setStatus(PromotionStatus.ACTIVE);

        if (request.getServiceIds() != null && !request.getServiceIds().isEmpty()) {
            Set<Catalog> services = new HashSet<>();
            for (Long serviceId : request.getServiceIds()) {
                Catalog catalog = catalogRepository.findById(serviceId)
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró el servicio con id: " + serviceId));
                if (!catalog.getCompany().getId().equals(companyId)) {
                    throw new IllegalArgumentException("El servicio no pertenece a la empresa.");
                }
                services.add(catalog);
            }
            promotion.setServices(services);
        }

        validateRules(promotion);
        promotion = promotionRepository.save(promotion);
        return promotionMapper.toResponse(promotion);
    }

    private static String normalizeCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return code.trim().toUpperCase(java.util.Locale.ROOT);
    }

    /** Reglas que no caben en las anotaciones porque dependen de varios campos. */
    public static void validateRules(Promotion promotion) {
        if (promotion.getDiscountType() == DiscountType.PERCENTAGE
            && promotion.getDiscountValue() != null
            && promotion.getDiscountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("El descuento en porcentaje no puede superar el 100 %.");
        }
        if (promotion.getStartDate() != null && promotion.getEndDate() != null
            && !promotion.getEndDate().isAfter(promotion.getStartDate())) {
            throw new IllegalArgumentException("La fecha de fin debe ser posterior a la fecha de inicio.");
        }
        if (promotion.getType() == PromotionType.COUPON
            && (promotion.getCode() == null || promotion.getCode().isBlank())) {
            throw new IllegalArgumentException("Un cupón necesita un código.");
        }
    }

    @Override
    public PromotionResponse update(Long companyId, Long promotionId, UpdatePromotionRequest request) {
        Promotion promotion = findPromotion(companyId, promotionId);

        if (request.getName() != null) promotion.setName(request.getName());
        if (request.getDescription() != null) promotion.setDescription(request.getDescription());
        if (request.getType() != null) promotion.setType(request.getType());
        if (request.getDiscountType() != null) promotion.setDiscountType(request.getDiscountType());
        if (request.getDiscountValue() != null) promotion.setDiscountValue(request.getDiscountValue());

        if (request.getCode() != null) {
            if (!request.getCode().trim().equalsIgnoreCase(String.valueOf(promotion.getCode()))
                && promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(companyId, request.getCode().trim()).isPresent()) {
                throw new ResourceAlreadyExistsException("Ya existe una promoción con ese código.");
            }
            promotion.setCode(normalizeCode(request.getCode()));
        }

        if (request.getStartDate() != null) promotion.setStartDate(request.getStartDate());
        if (request.getEndDate() != null) promotion.setEndDate(request.getEndDate());
        if (request.getMinPurchase() != null) promotion.setMinPurchase(request.getMinPurchase());
        if (request.getMaxUses() != null) promotion.setMaxUses(request.getMaxUses());
        if (request.getStatus() != null) promotion.setStatus(request.getStatus());

        if (request.getServiceIds() != null) {
            Set<Catalog> services = new HashSet<>();
            for (Long serviceId : request.getServiceIds()) {
                Catalog catalog = catalogRepository.findById(serviceId)
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró el servicio con id: " + serviceId));
                if (!catalog.getCompany().getId().equals(companyId)) {
                    throw new IllegalArgumentException("El servicio no pertenece a la empresa.");
                }
                services.add(catalog);
            }
            promotion.setServices(services);
        }

        validateRules(promotion);
        promotion = promotionRepository.save(promotion);
        return promotionMapper.toResponse(promotion);
    }

    @Override
    @Transactional(readOnly = true)
    public PromotionResponse findById(Long companyId, Long promotionId) {
        return promotionMapper.toResponse(findPromotion(companyId, promotionId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PromotionResponse> findAllByCompany(Long companyId) {
        companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la empresa con id: " + companyId));
        return promotionRepository.findAllByCompanyId(companyId)
            .stream().map(promotionMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PromotionResponse> findActiveByCompany(Long companyId) {
        companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la empresa con id: " + companyId));
        return promotionRepository.findAllByCompanyIdAndStatus(companyId, PromotionStatus.ACTIVE)
            .stream().map(promotionMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PromotionResponse findByCode(Long companyId, String code) {
        return promotionMapper.toResponse(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(companyId, code == null ? null : code.trim())
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró una promoción con el código: " + code)));
    }

    @Override
    public void deactivate(Long companyId, Long promotionId) {
        Promotion promotion = findPromotion(companyId, promotionId);
        promotion.setStatus(PromotionStatus.INACTIVE);
        promotionRepository.save(promotion);
    }

    @Override
    public Promotion findEntityByCode(Long companyId, String code) {
        return promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(companyId, code == null ? null : code.trim())
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró una promoción con el código: " + code));
    }

    @Override
    public Promotion findEntityById(Long companyId, Long promotionId) {
        return findPromotion(companyId, promotionId);
    }

    @Override
    public Promotion incrementUsedCount(Promotion promotion) {
        promotion.setUsedCount(
            (promotion.getUsedCount() == null ? 0 : promotion.getUsedCount()) + 1
        );
        return promotionRepository.save(promotion);
    }

    @Override
    public Promotion decrementUsedCount(Promotion promotion) {
        int current = promotion.getUsedCount() == null ? 0 : promotion.getUsedCount();
        promotion.setUsedCount(Math.max(0, current - 1));
        return promotionRepository.save(promotion);
    }

    private Promotion findPromotion(Long companyId, Long promotionId) {
        return promotionRepository.findByIdAndCompanyId(promotionId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la promoción con id: " + promotionId));
    }
}
