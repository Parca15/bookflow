package com.bookflow.auth.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RevokedTokensTest {

    @Test
    void revokedTokenStaysRevokedUntilItExpires() {
        RevokedTokens tokens = new RevokedTokens();
        tokens.revoke("abc", System.currentTimeMillis() + 60_000);

        assertTrue(tokens.isRevoked("abc"));
        assertFalse(tokens.isRevoked("otro"));
    }

    @Test
    void expiredTokensAreNotKept() {
        RevokedTokens tokens = new RevokedTokens();
        tokens.revoke("viejo", System.currentTimeMillis() - 1);

        assertFalse(tokens.isRevoked("viejo"));
    }
}
