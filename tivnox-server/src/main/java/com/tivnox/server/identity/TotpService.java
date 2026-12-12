package com.tivnox.server.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.secret.DefaultSecretGenerator;

/** RFC 6238 codes. Secrets are encrypted before they reach the database. */
@Component
public class TotpService {

    private final Clock clock;
    private final byte[] key;
    private final SecureRandom random = new SecureRandom();
    private final DefaultSecretGenerator secrets = new DefaultSecretGenerator();

    public TotpService(Clock clock, @Value("${tivnox.totp.encryption-key}") String encryptionKey) {
        this.clock = clock;
        byte[] raw = encryptionKey.getBytes(StandardCharsets.UTF_8);
        if (raw.length < 32) {
            throw new IllegalStateException("TOTP encryption key must be at least 32 bytes");
        }
        this.key = Arrays.copyOf(raw, 32);
    }

    public String newSecret() {
        return secrets.generate();
    }

    public String uri(String email, String secret) {
        return new QrData.Builder().label(email).secret(secret).issuer("Tivnox").build().getUri();
    }

    public boolean matches(String secret, String code) {
        if (code == null || !code.matches("\\d{6}")) {
            return false;
        }
        DefaultCodeVerifier verifier = new DefaultCodeVerifier(new DefaultCodeGenerator(), () -> clock.instant().getEpochSecond());
        verifier.setAllowedTimePeriodDiscrepancy(1);
        return verifier.isValidCode(secret, code);
    }

    public byte[] encrypt(String secret) {
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] body = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(body, 0, out, iv.length, body.length);
            return out;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public String decrypt(byte[] stored) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, Arrays.copyOf(stored, 12)));
            return new String(cipher.doFinal(Arrays.copyOfRange(stored, 12, stored.length)), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public List<String> newRecoveryCodes() {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            byte[] bytes = new byte[5];
            random.nextBytes(bytes);
            codes.add(HexFormat.of().formatHex(bytes));
        }
        return codes;
    }
}
