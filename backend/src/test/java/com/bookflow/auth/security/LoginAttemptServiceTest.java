package com.bookflow.auth.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptServiceTest {

    private final AtomicReference<Instant> now =
        new AtomicReference<>(Instant.parse("2026-12-09T12:00:00Z"));

    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };

    private final LoginAttemptService service = new LoginAttemptService(clock);

    @Test
    void blocks_account_after_max_failures_regardless_of_case() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES; i++) {
            service.checkAllowed("Admin@Test.com");
            service.loginFailed("Admin@Test.com");
        }
        assertThrows(LoginAttemptService.TooManyLoginAttemptsException.class,
            () -> service.checkAllowed("admin@test.com"));
        assertDoesNotThrow(() -> service.checkAllowed("otra@test.com"));
    }

    @Test
    void unblocks_after_window() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES; i++) {
            service.loginFailed("a@test.com");
        }
        now.set(now.get().plus(Duration.ofMinutes(LoginAttemptService.WINDOW_MINUTES + 1)));
        assertDoesNotThrow(() -> service.checkAllowed("a@test.com"));
    }

    @Test
    void success_resets_counter() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES - 1; i++) {
            service.loginFailed("a@test.com");
        }
        service.loginSucceeded("a@test.com");
        service.loginFailed("a@test.com");
        assertDoesNotThrow(() -> service.checkAllowed("a@test.com"));
    }
}
