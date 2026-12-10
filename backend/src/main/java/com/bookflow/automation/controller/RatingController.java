package com.bookflow.automation.controller;

import com.bookflow.automation.service.RatingReportService;
import com.bookflow.automation.service.RatingReportService.RatingSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Calificaciones de los clientes (las pide el bot de WhatsApp al completar la cita). */
@RestController
@RequestMapping("/api/v1/ratings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER')")
public class RatingController {

    private final RatingReportService service;

    @GetMapping("/summary")
    public RatingSummary summary(@RequestParam(defaultValue = "30") int days) {
        return service.summary(days);
    }
}
