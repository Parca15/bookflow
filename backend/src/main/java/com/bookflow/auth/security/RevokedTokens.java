package com.bookflow.auth.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tokens de sesiones cerradas con "Cerrar sesión". Sin esto, una cookie copiada antes
 * del logout seguía sirviendo hasta vencer. Se guarda solo el hash y hasta que el
 * token vence. Vive en memoria: el backend corre en una sola instancia y, tras un
 * reinicio, un token cerrado vuelve a servir solo hasta su vencimiento.
 */
@Component
public class RevokedTokens {

    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

    public void revoke(String token, long expiresAtMillis) {
        long now = System.currentTimeMillis();
        if (token == null || expiresAtMillis <= now) {
            return;
        }
        revoked.values().removeIf(expiry -> expiry <= now);
        revoked.put(hash(token), expiresAtMillis);
    }

    public boolean isRevoked(String token) {
        if (token == null) {
            return false;
        }
        Long expiry = revoked.get(hash(token));
        return expiry != null && expiry > System.currentTimeMillis();
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
