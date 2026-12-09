package com.bookflow.auth.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita los intentos fallidos de login por cuenta (email), sin importar desde
 * qué IP lleguen. Complementa al límite por IP de RateLimitFilter: aunque un
 * atacante rote IPs, cada cuenta solo admite {@value #MAX_FAILURES} claves
 * incorrectas cada {@value #WINDOW_MINUTES} minutos.
 */
@Component
public class LoginAttemptService {

    static final int MAX_FAILURES = 10;
    static final long WINDOW_MINUTES = 15;
    private static final long WINDOW_MS = WINDOW_MINUTES * 60_000;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    /** Lanza TooManyLoginAttemptsException si la cuenta está bloqueada temporalmente. */
    public void checkAllowed(String email) {
        Attempts a = attempts.get(key(email));
        if (a != null && a.isBlocked(clock.millis())) {
            throw new TooManyLoginAttemptsException();
        }
    }

    public void loginFailed(String email) {
        long now = clock.millis();
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.values().removeIf(a -> a.isExpired(now));
        }
        attempts.compute(key(email), (k, a) -> {
            if (a == null || a.isExpired(now)) {
                return new Attempts(now, 1);
            }
            return new Attempts(a.windowStart, a.failures + 1);
        });
    }

    public void loginSucceeded(String email) {
        attempts.remove(key(email));
    }

    private static String key(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private record Attempts(long windowStart, int failures) {
        boolean isExpired(long now) {
            return now - windowStart > WINDOW_MS;
        }

        boolean isBlocked(long now) {
            return !isExpired(now) && failures >= MAX_FAILURES;
        }
    }

    public static class TooManyLoginAttemptsException extends RuntimeException {
        public TooManyLoginAttemptsException() {
            super("Demasiados intentos fallidos para esta cuenta. Intenta de nuevo en "
                + WINDOW_MINUTES + " minutos.");
        }
    }
}
