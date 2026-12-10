package com.bookflow.automation.whatsapp;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Citas que el propio cliente canceló desde el bot (o desde n8n). El bot ya le confirmó
 * la cancelación en el chat, así que el aviso automático de "tu cita fue cancelada" sobra.
 * Vive en memoria: el aviso sale segundos después de cancelar, en la misma instancia.
 */
@Component
public class SelfServiceCancellations {

    private static final Duration TTL = Duration.ofMinutes(10);

    private final Map<Long, Instant> marked = new ConcurrentHashMap<>();

    public void mark(Long appointmentId) {
        if (appointmentId == null) {
            return;
        }
        Instant now = Instant.now();
        marked.values().removeIf(at -> at.isBefore(now.minus(TTL)));
        marked.put(appointmentId, now);
    }

    /** true (una sola vez) si la cita se canceló desde el bot hace poco. */
    public boolean consume(Long appointmentId) {
        if (appointmentId == null) {
            return false;
        }
        Instant at = marked.remove(appointmentId);
        return at != null && at.isAfter(Instant.now().minus(TTL));
    }
}
