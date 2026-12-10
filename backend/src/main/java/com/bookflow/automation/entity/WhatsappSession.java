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

    /** Cuándo el cliente pidió hablar con una persona (null si el bot atiende). */
    @Column(name = "handoff_at")
    private LocalDateTime handoffAt;

    /** Nombre del perfil de WhatsApp, para mostrarlo en la lista de chats que esperan asesor. */
    @Column(name = "contact_name", length = 120)
    private String contactName;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
