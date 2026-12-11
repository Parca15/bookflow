package com.bookflow.promotion.service;

import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.promotion.dto.request.CreatePromotionRequest;
import com.bookflow.promotion.dto.request.UpdatePromotionRequest;
import com.bookflow.promotion.entity.DiscountType;
import com.bookflow.promotion.entity.Promotion;
import com.bookflow.promotion.entity.PromotionStatus;
import com.bookflow.promotion.entity.PromotionType;
import com.bookflow.promotion.mapper.PromotionMapper;
import com.bookflow.promotion.repository.PromotionRepository;
import com.bookflow.promotion.service.impl.PromotionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PromotionServiceImplTest {

    @Mock
    private PromotionRepository promotionRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CatalogRepository catalogRepository;

    @Mock
    private PromotionMapper promotionMapper;

    @InjectMocks
    private PromotionServiceImpl promotionService;

    private Company company;
    private CreatePromotionRequest request;

    @BeforeEach
    void setUp() {
        company = new Company();
        company.setId(1L);

        request = new CreatePromotionRequest();
        request.setName("Black Friday");
        request.setType(PromotionType.COUPON);
        request.setDiscountType(DiscountType.PERCENTAGE);
        request.setDiscountValue(new BigDecimal("20"));
        request.setCode("BF20");
        request.setStartDate(LocalDateTime.now());
        request.setEndDate(LocalDateTime.now().plusDays(7));
    }

    private Catalog catalogOf(Long id, Long companyId) {
        Company owner = new Company();
        owner.setId(companyId);
        Catalog catalog = new Catalog();
        catalog.setId(id);
        catalog.setCompany(owner);
        return catalog;
    }

    @Test
    void create_success_setsActiveStatusAndZeroUses() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "BF20")).thenReturn(Optional.empty());
        when(promotionRepository.save(any(Promotion.class))).thenAnswer(inv -> inv.getArgument(0));

        promotionService.create(1L, request);

        ArgumentCaptor<Promotion> captor = ArgumentCaptor.forClass(Promotion.class);
        verify(promotionRepository).save(captor.capture());
        Promotion saved = captor.getValue();
        assertEquals(PromotionStatus.ACTIVE, saved.getStatus());
        assertEquals(0, saved.getUsedCount());
        assertEquals("BF20", saved.getCode());
        assertSame(company, saved.getCompany());
    }

    @Test
    void create_normalizesCodeToUpperCase() {
        request.setCode("  bf20 ");
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "bf20")).thenReturn(Optional.empty());
        when(promotionRepository.save(any(Promotion.class))).thenAnswer(inv -> inv.getArgument(0));

        promotionService.create(1L, request);

        ArgumentCaptor<Promotion> captor = ArgumentCaptor.forClass(Promotion.class);
        verify(promotionRepository).save(captor.capture());
        assertEquals("BF20", captor.getValue().getCode());
    }

    @Test
    void create_companyNotFound_throws() {
        when(companyRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> promotionService.create(1L, request));
        verify(promotionRepository, never()).save(any());
    }

    @Test
    void create_duplicateCode_throws() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "BF20"))
            .thenReturn(Optional.of(new Promotion()));

        assertThrows(ResourceAlreadyExistsException.class, () -> promotionService.create(1L, request));
        verify(promotionRepository, never()).save(any());
    }

    @Test
    void create_serviceFromOtherCompany_throws() {
        request.setServiceIds(List.of(5L));
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "BF20")).thenReturn(Optional.empty());
        when(catalogRepository.findById(5L)).thenReturn(Optional.of(catalogOf(5L, 2L)));

        assertThrows(IllegalArgumentException.class, () -> promotionService.create(1L, request));
        verify(promotionRepository, never()).save(any());
    }

    @Test
    void create_withOwnServices_attachesThem() {
        request.setServiceIds(List.of(5L));
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "BF20")).thenReturn(Optional.empty());
        when(catalogRepository.findById(5L)).thenReturn(Optional.of(catalogOf(5L, 1L)));
        when(promotionRepository.save(any(Promotion.class))).thenAnswer(inv -> inv.getArgument(0));

        promotionService.create(1L, request);

        ArgumentCaptor<Promotion> captor = ArgumentCaptor.forClass(Promotion.class);
        verify(promotionRepository).save(captor.capture());
        assertEquals(1, captor.getValue().getServices().size());
    }

    @Test
    void update_sameCode_doesNotCheckDuplicate() {
        Promotion existing = new Promotion();
        existing.setId(10L);
        existing.setCode("BF20");
        when(promotionRepository.findByIdAndCompanyId(10L, 1L)).thenReturn(Optional.of(existing));
        when(promotionRepository.save(existing)).thenReturn(existing);

        UpdatePromotionRequest update = new UpdatePromotionRequest();
        update.setCode("BF20");
        update.setName("Nuevo nombre");

        promotionService.update(1L, 10L, update);

        verify(promotionRepository, never()).findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(any(), any());
        assertEquals("Nuevo nombre", existing.getName());
    }

    @Test
    void update_codeTakenByAnother_throws() {
        Promotion existing = new Promotion();
        existing.setId(10L);
        existing.setCode("OLD");
        when(promotionRepository.findByIdAndCompanyId(10L, 1L)).thenReturn(Optional.of(existing));
        when(promotionRepository.findFirstByCompanyIdAndCodeIgnoreCaseOrderByIdAsc(1L, "BF20"))
            .thenReturn(Optional.of(new Promotion()));

        UpdatePromotionRequest update = new UpdatePromotionRequest();
        update.setCode("BF20");

        assertThrows(ResourceAlreadyExistsException.class, () -> promotionService.update(1L, 10L, update));
    }

    @Test
    void findById_otherTenant_throwsNotFound() {
        when(promotionRepository.findByIdAndCompanyId(10L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> promotionService.findById(2L, 10L));
    }

    @Test
    void deactivate_setsInactive() {
        Promotion existing = new Promotion();
        existing.setStatus(PromotionStatus.ACTIVE);
        when(promotionRepository.findByIdAndCompanyId(10L, 1L)).thenReturn(Optional.of(existing));

        promotionService.deactivate(1L, 10L);

        assertEquals(PromotionStatus.INACTIVE, existing.getStatus());
        verify(promotionRepository).save(existing);
    }

    @Test
    void incrementUsedCount_handlesNullAndIncrements() {
        Promotion promotion = new Promotion();
        promotion.setUsedCount(null);
        when(promotionRepository.save(promotion)).thenReturn(promotion);

        promotionService.incrementUsedCount(promotion);
        assertEquals(1, promotion.getUsedCount());

        promotionService.incrementUsedCount(promotion);
        assertEquals(2, promotion.getUsedCount());
    }

    // ---------- reglas entre campos ----------

    private static com.bookflow.promotion.entity.Promotion rulesPromotion() {
        com.bookflow.promotion.entity.Promotion p = new com.bookflow.promotion.entity.Promotion();
        p.setType(com.bookflow.promotion.entity.PromotionType.COUPON);
        p.setCode("QA");
        p.setDiscountType(com.bookflow.promotion.entity.DiscountType.PERCENTAGE);
        p.setDiscountValue(new java.math.BigDecimal("20"));
        p.setStartDate(java.time.LocalDateTime.of(2026, 12, 1, 0, 0));
        p.setEndDate(java.time.LocalDateTime.of(2026, 12, 31, 0, 0));
        return p;
    }

    @org.junit.jupiter.api.Test
    void validateRules_validCoupon_passes() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
            () -> com.bookflow.promotion.service.impl.PromotionServiceImpl.validateRules(rulesPromotion()));
    }

    @org.junit.jupiter.api.Test
    void validateRules_percentageOver100_throws() {
        com.bookflow.promotion.entity.Promotion p = rulesPromotion();
        p.setDiscountValue(new java.math.BigDecimal("150"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> com.bookflow.promotion.service.impl.PromotionServiceImpl.validateRules(p));
    }

    @org.junit.jupiter.api.Test
    void validateRules_endBeforeStart_throws() {
        com.bookflow.promotion.entity.Promotion p = rulesPromotion();
        p.setEndDate(java.time.LocalDateTime.of(2026, 11, 1, 0, 0));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> com.bookflow.promotion.service.impl.PromotionServiceImpl.validateRules(p));
    }

    @org.junit.jupiter.api.Test
    void validateRules_couponWithoutCode_throws() {
        com.bookflow.promotion.entity.Promotion p = rulesPromotion();
        p.setCode(" ");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> com.bookflow.promotion.service.impl.PromotionServiceImpl.validateRules(p));
    }
}
