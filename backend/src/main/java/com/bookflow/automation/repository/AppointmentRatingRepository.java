package com.bookflow.automation.repository;

import com.bookflow.automation.entity.AppointmentRating;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentRatingRepository extends JpaRepository<AppointmentRating, Long> {

    boolean existsByAppointmentId(Long appointmentId);

    Optional<AppointmentRating> findByAppointmentId(Long appointmentId);

    /** Promedio y cantidad por profesional desde una fecha: [employeeId, promedio, cantidad]. */
    @Query("""
        SELECT r.employeeId, AVG(r.score), COUNT(r) FROM AppointmentRating r
        WHERE r.companyId = :companyId AND r.createdAt >= :from
        GROUP BY r.employeeId
        """)
    List<Object[]> summaryByEmployee(@Param("companyId") Long companyId, @Param("from") LocalDateTime from);

    List<AppointmentRating> findAllByCompanyIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
        Long companyId, LocalDateTime from, Pageable pageable
    );
}
