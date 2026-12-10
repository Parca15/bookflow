package com.bookflow.automation.controller;

import com.bookflow.automation.service.WhatsappHandoffService;
import com.bookflow.automation.service.WhatsappHandoffService.HandoffItem;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Chats de WhatsApp que pidieron un asesor, para atenderlos y devolverlos al bot. */
@RestController
@RequestMapping("/api/v1/whatsapp/handoffs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER') or hasRole('RECEPTIONIST')")
public class WhatsappHandoffController {

    private final WhatsappHandoffService service;

    @GetMapping
    public List<HandoffItem> list() {
        return service.list();
    }

    @PostMapping("/{id}/release")
    public ResponseEntity<Void> release(@PathVariable Long id) {
        service.release(id);
        return ResponseEntity.noContent().build();
    }
}
