package com.AnnSavak.AnnSavak.service;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import dev.samstevens.totp.util.Utils;
import org.springframework.stereotype.Service;

@Service
public class AdminTwoFactorService {

    private final SecretGenerator secretGenerator;
    private final CodeGenerator codeGenerator;

    public AdminTwoFactorService() {
        this.secretGenerator = new DefaultSecretGenerator();
        this.codeGenerator = new DefaultCodeGenerator();
    }

    public String generateSecret() {
        return secretGenerator.generate();
    }

    public String generateQrCode(String email, String secret) {

        try {
            QrData data = new QrData.Builder()
                    .label(email)
                    .secret(secret)
                    .issuer("AnnSavak")
                    .algorithm(HashingAlgorithm.SHA1)
                    .digits(6)
                    .period(30)
                    .build();

            ZxingPngQrGenerator generator = new ZxingPngQrGenerator();

            byte[] imageData = generator.generate(data);

            return Utils.getDataUriForImage(
                    imageData,
                    generator.getImageMimeType()
            );

        } catch (Exception e) {
            throw new RuntimeException("Could not generate 2FA QR code", e);
        }
    }

    public boolean verifyCode(String secret, String code) {

        if (secret == null || code == null || code.length() != 6) {
            return false;
        }

        DefaultCodeVerifier verifier = new DefaultCodeVerifier(
                codeGenerator,
                new SystemTimeProvider()
        );

        return verifier.isValidCode(secret, code);
    }
}