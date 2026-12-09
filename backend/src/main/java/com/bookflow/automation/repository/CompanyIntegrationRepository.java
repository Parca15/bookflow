package com.bookflow.automation.repository;

import com.bookflow.automation.entity.CompanyIntegration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompanyIntegrationRepository extends JpaRepository<CompanyIntegration, Long> {

    Optional<CompanyIntegration> findByCompanyId(Long companyId);

    Optional<CompanyIntegration> findByApiKeyHash(String apiKeyHash);

    @Query("SELECT ci.company.id FROM CompanyIntegration ci WHERE ci.enabled = true")
    List<Long> findEnabledCompanyIds();

    Optional<CompanyIntegration> findByWhatsappInstance(String whatsappInstance);

    /** Empresas que reciben recordatorios: por n8n (si hay webhook) o por WhatsApp directo. */
    @Query("""
        SELECT ci FROM CompanyIntegration ci
        WHERE (:includeN8n = true AND ci.enabled = true)
           OR (ci.whatsappEnabled = true AND ci.whatsappInstance IS NOT NULL
               AND ci.whatsappProvider <> com.bookflow.automation.whatsapp.WhatsappProviderType.NONE)
        """)
    List<CompanyIntegration> findReminderIntegrations(@Param("includeN8n") boolean includeN8n);
}
