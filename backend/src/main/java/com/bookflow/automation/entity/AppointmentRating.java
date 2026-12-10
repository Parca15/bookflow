package com.bookflow.automation.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Calificación (1 a 5) que el cliente le dio a una cita por WhatsApp. */
@Entity
@Table(name = "appointment_ratings")
@Getter
@Setter
public class AppointmentRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "appointment_id", nullable = false, unique = true)
    private Long appointmentId;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(nullable = false)
    private short score;

    @Column(length = 500)
    private String comment;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
