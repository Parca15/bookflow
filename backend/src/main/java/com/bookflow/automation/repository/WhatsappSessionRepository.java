package com.bookflow.automation.repository;

import com.bookflow.automation.entity.WhatsappSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WhatsappSessionRepository extends JpaRepository<WhatsappSession, Long> {

    Optional<WhatsappSession> findByCompanyIdAndPhone(Long companyId, String phone);
}
