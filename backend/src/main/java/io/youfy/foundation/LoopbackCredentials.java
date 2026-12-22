package io.youfy.foundation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public record LoopbackCredentials(String control, String session) {
    public LoopbackCredentials {
        if (!valid(control) || !valid(session) || control.equals(session)) {
            throw new IllegalArgumentException("Credenciais da instância inválidas.");
        }
    }

    private static boolean valid(String token) {
        return token != null && token.matches("[0-9a-f]{64}");
    }

    boolean matches(String supplied, boolean renderer) {
        if (!valid(supplied)) return false;
        String expected = renderer ? session : control;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
            supplied.getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public String toString() {
        return "LoopbackCredentials[redacted]";
    }
}
