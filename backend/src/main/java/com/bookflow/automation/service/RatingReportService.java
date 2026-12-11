package com.bookflow.automation.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.entity.AppointmentRating;
import com.bookflow.automation.repository.AppointmentRatingRepository;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.entity.EmployeeStatus;
import com.bookflow.employee.repository.EmployeeRepository;
import com.bookflow.settings.service.CurrentCompanyResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Calificaciones que los clientes dejaron por WhatsApp, por profesional. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RatingReportService {

    private static final int RECENT = 10;

    private final AppointmentRatingRepository ratingRepository;
    private final EmployeeRepository employeeRepository;
    private final CurrentCompanyResolver companyResolver;
    private final AutomationProperties properties;

    public record EmployeeRating(Long employeeId, String employeeName, double average, long count) {
    }

    public record RecentRating(int score, String comment, String employeeName, LocalDateTime createdAt) {
    }

    public record RatingSummary(double average, long count, List<EmployeeRating> byEmployee, List<RecentRating> recent) {
    }

    public RatingSummary summary(int days) {
        Long companyId = companyResolver.currentCompanyId();
        LocalDateTime from = LocalDateTime.now(properties.zoneId()).minusDays(Math.max(1, Math.min(days, 365)));
        Map<Long, String> names = java.util.stream.Stream.of(EmployeeStatus.values())
            .flatMap(st -> employeeRepository.findAllByCompanyIdAndStatus(companyId, st).stream())
            .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        List<EmployeeRating> byEmployee = ratingRepository.summaryByEmployee(companyId, from).stream()
            .map(r -> new EmployeeRating((Long) r[0], names.getOrDefault((Long) r[0], "Sin profesional"),
                round(((Number) r[1]).doubleValue()), ((Number) r[2]).longValue()))
            .sorted(Comparator.comparingDouble(EmployeeRating::average).reversed())
            .toList();
        long count = byEmployee.stream().mapToLong(EmployeeRating::count).sum();
        double average = count == 0 ? 0 : round(byEmployee.stream()
            .mapToDouble(e -> e.average() * e.count()).sum() / count);

        List<RecentRating> recent = ratingRepository
            .findAllByCompanyIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(companyId, from, PageRequest.of(0, RECENT))
            .stream()
            .map(r -> new RecentRating(r.getScore(), r.getComment(),
                r.getEmployeeId() == null ? null : names.get(r.getEmployeeId()), r.getCreatedAt()))
            .toList();
        return new RatingSummary(average, count, byEmployee, recent);
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
