package com.bookflow.automation.repository;

import com.bookflow.automation.entity.CompanyIntegration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CompanyIntegrationRepository extends JpaRepository<CompanyIntegration, Long> {

    Optional<CompanyIntegration> findByCompanyId(Long companyId);

    Optional<CompanyIntegration> findByApiKeyHash(String apiKeyHash);

    @Query("SELECT ci.company.id FROM CompanyIntegration ci WHERE ci.enabled = true")
    List<Long> findEnabledCompanyIds();
}
