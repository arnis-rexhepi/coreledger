package dev.coreledger.ledger.auth.twofactor;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Encrypts small secrets (two-factor keys) before they are stored, with AES-256-GCM. A copy of the
 * database alone is then not enough to generate someone's sign-in codes.
 */
@Component
public class SecretCipher {

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    // Marks the format, so a different scheme can be introduced later without guessing.
    private static final String PREFIX = "v1:";

    private final SecretKey key;

    public SecretCipher(CoreLedgerProperties properties) {
        this.key = new SecretKeySpec(keyBytes(properties.security().dataEncryptionKey()), "AES");
    }

    /** Encrypts a value. Each call uses a new random IV, so equal inputs give different outputs. */
    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + encrypted.length)
                    .put(iv)
                    .put(encrypted)
                    .array();
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt secret", e);
        }
    }

    /** Decrypts a value made by {@link #encrypt}. Fails if it was changed or made with another key. */
    public String decrypt(String stored) {
        if (!stored.startsWith(PREFIX)) {
            throw new IllegalStateException("Unknown secret format");
        }
        try {
            byte[] data = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not decrypt secret", e);
        }
    }

    private static byte[] keyBytes(String configured) {
        if (configured.isBlank()) {
            log.warn("coreledger.security.data-encryption-key is not set. Using a built-in development key;"
                    + " set DATA_ENCRYPTION_KEY before running this anywhere real.");
            return sha256("coreledger-local-development-key");
        }
        byte[] decoded = Base64.getDecoder().decode(configured.trim());
        if (decoded.length != 32) {
            throw new IllegalStateException("DATA_ENCRYPTION_KEY must be 32 bytes, Base64-encoded");
        }
        return decoded;
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
