package com.bookflow.einvoice.repository;

import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CompanyEInvoiceSettingsRepository extends JpaRepository<CompanyEInvoiceSettings, Long> {

    /** Bloquea la fila para tomar el siguiente consecutivo sin que dos cajas usen el mismo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CompanyEInvoiceSettings s WHERE s.companyId = :companyId")
    Optional<CompanyEInvoiceSettings> findForUpdate(@Param("companyId") Long companyId);
}
