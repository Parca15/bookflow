package com.bookflow.automation.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Paso en el que va cada cliente dentro del bot de WhatsApp por menús. */
@Entity
@Table(name = "whatsapp_sessions")
@Getter
@Setter
public class WhatsappSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(nullable = false, length = 30)
    private String state;

    @Column(columnDefinition = "TEXT")
    private String data;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
