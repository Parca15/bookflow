package com.bookflow.automation.whatsapp;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Citas que el propio cliente canceló o movió desde el bot (o desde n8n). El bot ya se lo
 * confirmó en el chat, así que el aviso automático de "tu cita fue cancelada/cambió" sobra.
 * También guarda las citas que se cancelaron solas por no pagar el abono, para que el aviso
 * le explique al cliente el motivo.
 * Vive en memoria: el aviso sale segundos después de cancelar, en la misma instancia.
 */
@Component
public class SelfServiceCancellations {

    private static final Duration TTL = Duration.ofMinutes(10);

    private final Map<Long, Instant> marked = new ConcurrentHashMap<>();
    private final Map<Long, Instant> unpaidDeposit = new ConcurrentHashMap<>();

    /** La cita se va a cancelar sola porque no se pagó el abono a tiempo. */
    public void markUnpaidDeposit(Long appointmentId) {
        put(unpaidDeposit, appointmentId);
    }

    /** true (una sola vez) si la cita se canceló por no pagar el abono. */
    public boolean consumeUnpaidDeposit(Long appointmentId) {
        return take(unpaidDeposit, appointmentId);
    }

    public void mark(Long appointmentId) {
        put(marked, appointmentId);
    }

    private static void put(Map<Long, Instant> map, Long appointmentId) {
        if (appointmentId == null) {
            return;
        }
        Instant now = Instant.now();
        map.values().removeIf(at -> at.isBefore(now.minus(TTL)));
        map.put(appointmentId, now);
    }

    private static boolean take(Map<Long, Instant> map, Long appointmentId) {
        if (appointmentId == null) {
            return false;
        }
        Instant at = map.remove(appointmentId);
        return at != null && at.isAfter(Instant.now().minus(TTL));
    }

    /** true (una sola vez) si la cita se canceló desde el bot hace poco. */
    public boolean consume(Long appointmentId) {
        return take(marked, appointmentId);
    }
}
