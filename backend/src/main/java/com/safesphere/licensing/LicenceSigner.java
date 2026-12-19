package com.safesphere.licensing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesphere.licensing.dto.SignedLicenceFile;
import com.safesphere.licensing.dto.SignedLicencePayload;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Optional;

/**
 * Signs and verifies licence files using RSA (SHA256withRSA).
 * Keys are read from environment variables; in dev/test when unset,
 * an ephemeral 2048-bit key pair is generated at startup.
 */
@Slf4j
@Component
public class LicenceSigner {

    public static final String ALGORITHM = "SHA256withRSA";

    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final ObjectMapper objectMapper;

    public LicenceSigner(
            ObjectMapper objectMapper,
            @Value("${safesphere.licensing.rsa-private-key:}") String privateKeyBase64,
            @Value("${safesphere.licensing.rsa-public-key:}") String publicKeyBase64,
            @Value("${spring.profiles.active:dev}") String activeProfiles
    ) {
        this.objectMapper = objectMapper;
        boolean hasKeys = privateKeyBase64 != null && !privateKeyBase64.isBlank()
                && publicKeyBase64 != null && !publicKeyBase64.isBlank();
        if (hasKeys) {
            this.privateKey = decodePrivateKey(privateKeyBase64);
            this.publicKey = decodePublicKey(publicKeyBase64);
        } else if (activeProfiles != null && activeProfiles.contains("prod")) {
            throw new IllegalStateException(
                    "LICENCE_RSA_PRIVATE_KEY and LICENCE_RSA_PUBLIC_KEY must be configured when running with prod profile"
            );
        } else {
            log.warn("LICENCE_RSA_PRIVATE_KEY/PUBLIC_KEY not configured; generating ephemeral RSA-2048 key pair for this process");
            KeyPair pair = generateKeyPair();
            this.privateKey = pair.getPrivate();
            this.publicKey = pair.getPublic();
        }
    }

    public SignedLicenceFile sign(SignedLicencePayload payload) {
        try {
            byte[] jsonBytes = objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
            Signature signer = Signature.getInstance(ALGORITHM);
            signer.initSign(privateKey);
            signer.update(jsonBytes);
            byte[] sigBytes = signer.sign();

            return new SignedLicenceFile(
                    Base64.getEncoder().encodeToString(jsonBytes),
                    Base64.getEncoder().encodeToString(sigBytes),
                    ALGORITHM
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign licence payload", ex);
        }
    }

    public Optional<SignedLicencePayload> verifyAndDecode(SignedLicenceFile file) {
        if (file == null || !ALGORITHM.equals(file.algorithm())) {
            return Optional.empty();
        }
        try {
            byte[] jsonBytes = Base64.getDecoder().decode(file.payloadBase64());
            byte[] sigBytes = Base64.getDecoder().decode(file.signatureBase64());

            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(publicKey);
            verifier.update(jsonBytes);
            if (!verifier.verify(sigBytes)) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(jsonBytes, SignedLicencePayload.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    public String signBytesToBase64(byte[] data) {
        try {
            Signature signer = Signature.getInstance(ALGORITHM);
            signer.initSign(privateKey);
            signer.update(data);
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign payload", ex);
        }
    }

    public boolean verifyBytesSignature(byte[] data, String signatureBase64, String algorithm) {
        if (!ALGORITHM.equals(algorithm) || data == null || signatureBase64 == null || signatureBase64.isBlank()) {
            return false;
        }
        try {
            byte[] sigBytes = Base64.getDecoder().decode(signatureBase64);
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(publicKey);
            verifier.update(data);
            return verifier.verify(sigBytes);
        } catch (Exception ex) {
            return false;
        }
    }

    private KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate RSA key pair", ex);
        }
    }

    private PrivateKey decodePrivateKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(stripPemHeaders(base64));
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid LICENCE_RSA_PRIVATE_KEY", ex);
        }
    }

    private PublicKey decodePublicKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(stripPemHeaders(base64));
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid LICENCE_RSA_PUBLIC_KEY", ex);
        }
    }

    private String stripPemHeaders(String key) {
        return key
                .replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("\\s+", "");
    }
}
