package com.tivnox.server.shared;

import java.security.MessageDigest;
import java.util.HexFormat;

public final class TokenHashes {

    private TokenHashes() {
    }

    public static String sha256(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
