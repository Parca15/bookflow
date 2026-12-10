package com.bookflow.automation.repository;

import com.bookflow.automation.entity.WhatsappSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface WhatsappSessionRepository extends JpaRepository<WhatsappSession, Long> {

    Optional<WhatsappSession> findByCompanyIdAndPhone(Long companyId, String phone);

    Optional<WhatsappSession> findByIdAndCompanyId(Long id, Long companyId);

    List<WhatsappSession> findAllByCompanyIdAndStateAndUpdatedAtAfterOrderByHandoffAtAsc(
        Long companyId, String state, LocalDateTime after
    );
}
