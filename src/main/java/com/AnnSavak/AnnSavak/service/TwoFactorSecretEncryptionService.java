
package com.AnnSavak.AnnSavak.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class TwoFactorSecretEncryptionService {

    private static final String PREFIX = "ENC:v1:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 128;
    private static final int KEY_LENGTH = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${TWO_FACTOR_ENCRYPTION_KEY:}")
    private String encodedKey;

    public boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    public String encrypt(String plainText) {

        if (plainText == null || plainText.isBlank()) {
            return plainText;
        }

        if (isEncrypted(plainText)) {
            return plainText;
        }

        try {
            byte[] key = getEncryptionKey();

            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

            SecretKeySpec secretKey =
                    new SecretKeySpec(key, "AES");

            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    secretKey,
                    new GCMParameterSpec(TAG_LENGTH, iv)
            );

            byte[] encrypted = cipher.doFinal(
                    plainText.getBytes(StandardCharsets.UTF_8)
            );

            byte[] combined = ByteBuffer
                    .allocate(iv.length + encrypted.length)
                    .put(iv)
                    .put(encrypted)
                    .array();

            return PREFIX + Base64.getEncoder()
                    .encodeToString(combined);

        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                    "Could not encrypt 2FA secret", e
            );
        }
    }

    public String decrypt(String storedValue) {

        if (storedValue == null || storedValue.isBlank()) {
            return storedValue;
        }

        // Support existing plaintext secrets during migration.
        if (!isEncrypted(storedValue)) {
            return storedValue;
        }

        try {
            byte[] key = getEncryptionKey();

            byte[] combined = Base64.getDecoder().decode(
                    storedValue.substring(PREFIX.length())
            );

            if (combined.length <= IV_LENGTH) {
                throw new IllegalArgumentException(
                        "Invalid encrypted 2FA secret"
                );
            }

            byte[] iv = new byte[IV_LENGTH];
            byte[] encrypted = new byte[combined.length - IV_LENGTH];

            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);
            System.arraycopy(
                    combined, IV_LENGTH,
                    encrypted, 0, encrypted.length
            );

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

            SecretKeySpec secretKey =
                    new SecretKeySpec(key, "AES");

            cipher.init(
                    Cipher.DECRYPT_MODE,
                    secretKey,
                    new GCMParameterSpec(TAG_LENGTH, iv)
            );

            byte[] decrypted = cipher.doFinal(encrypted);

            return new String(
                    decrypted, StandardCharsets.UTF_8
            );

        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Could not decrypt 2FA secret. Check encryption key.",
                    e
            );
        }
    }

    private byte[] getEncryptionKey() {

        if (encodedKey == null || encodedKey.isBlank()) {
            throw new IllegalStateException(
                    "TWO_FACTOR_ENCRYPTION_KEY is not configured"
            );
        }

        byte[] key;

        try {
            key = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Invalid TWO_FACTOR_ENCRYPTION_KEY format", e
            );
        }

        if (key.length != KEY_LENGTH) {
            throw new IllegalStateException(
                    "TWO_FACTOR_ENCRYPTION_KEY must decode to 32 bytes"
            );
        }

        return key;
    }
}
