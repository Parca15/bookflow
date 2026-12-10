package com.bookflow.einvoice;

import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.entity.DocumentType;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.EInvoiceSettingsResponse;
import com.bookflow.einvoice.dto.EInvoiceSettingsDtos.UpdateEInvoiceSettingsRequest;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.EInvoiceProviderType;
import com.bookflow.einvoice.provider.EInvoiceProviders;
import com.bookflow.einvoice.provider.ElectronicInvoiceProvider;
import com.bookflow.einvoice.repository.CompanyEInvoiceSettingsRepository;
import com.bookflow.einvoice.service.EInvoiceSettingsService;
import com.bookflow.settings.service.CurrentCompanyResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EInvoiceSettingsServiceTest {

    @Mock private CurrentCompanyResolver companyResolver;
    @Mock private CompanyEInvoiceSettingsRepository repository;
    @Mock private CompanyRepository companyRepository;
    @Mock private EInvoiceProviders providers;
    @Mock private ElectronicInvoiceProvider provider;
    @InjectMocks private EInvoiceSettingsService service;

    private Company company;

    @BeforeEach
    void setUp() {
        company = new Company();
        company.setId(3L);
        company.setDocumentType(DocumentType.NIT);
        company.setDocumentNumber("900123456");
        when(companyResolver.currentCompanyId()).thenReturn(3L);
        when(companyRepository.findById(3L)).thenReturn(Optional.of(company));
        when(repository.findById(3L)).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(providers.active()).thenReturn(Optional.of(provider));
        when(provider.type()).thenReturn(EInvoiceProviderType.MATIAS);
        when(provider.configured()).thenReturn(true);
        when(provider.requiresAccountId()).thenReturn(true);
    }

    private static UpdateEInvoiceSettingsRequest request(boolean enabled, String account, Long from, Long to, Long next) {
        return new UpdateEInvoiceSettingsRequest(enabled, EInvoiceDocumentKind.INVOICE, account, "18760000001", "fe",
            from, to, next, null, true, new BigDecimal("19"), true, null);
    }

    @Test
    void guarda_yElSiguienteNumeroArrancaEnElRango() {
        EInvoiceSettingsResponse r = service.update(request(true, "uuid-1", 1L, 5000L, null));

        assertTrue(r.enabled());
        assertEquals("FE", r.prefix());
        assertEquals(1L, r.nextNumber());
        assertEquals(EInvoiceProviderType.MATIAS, r.serverProvider());
        assertEquals("900123456", r.companyDocumentNumber());
    }

    @Test
    void rangoAlReves_oSiguienteFuera() {
        assertThrows(BusinessException.class, () -> service.update(request(false, null, 10L, 5L, null)));
        assertThrows(BusinessException.class, () -> service.update(request(false, null, 1L, 5L, 6L)));
    }

    @Test
    void encender_exigeCuentaResolucionYNit() {
        assertThrows(BusinessException.class, () -> service.update(request(true, null, 1L, 5L, null)));
        company.setDocumentNumber(null);
        assertThrows(BusinessException.class, () -> service.update(request(true, "uuid", 1L, 5L, null)));
    }

    @Test
    void estadoParaLaCaja() {
        CompanyEInvoiceSettings s = new CompanyEInvoiceSettings();
        s.setEnabled(true);
        s.setDocumentKind(EInvoiceDocumentKind.POS);
        when(repository.findById(3L)).thenReturn(Optional.of(s));

        var status = service.status();
        assertTrue(status.enabled());
        assertTrue(status.ready());
        assertEquals(EInvoiceDocumentKind.POS, status.documentKind());

        when(provider.configured()).thenReturn(false);
        assertFalse(service.status().ready());
    }
}
