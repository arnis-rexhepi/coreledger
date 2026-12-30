package dev.coreledger.ledger.security;

import com.nimbusds.jose.jwk.RSAKey;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The RSA key pair used to sign access tokens. The private key comes from configuration in production;
 * locally a fresh key is generated on startup (so tokens stop working after a restart, which is fine for dev).
 */
@Component
public class JwtKeys {

    private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

    private final RSAKey rsaKey;

    public JwtKeys(CoreLedgerProperties properties) {
        KeyPair keyPair = properties.security().jwtPrivateKey().isBlank()
                ? generate()
                : fromPem(properties.security().jwtPrivateKey());
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        this.rsaKey = new RSAKey.Builder(publicKey)
                .privateKey(keyPair.getPrivate())
                .keyID(thumbprint(publicKey))
                .build();
    }

    /** Public and private key, used for signing. */
    public RSAKey signingKey() {
        return rsaKey;
    }

    /** Only the public half, safe to publish at /.well-known/jwks.json. */
    public RSAKey publicKey() {
        return rsaKey.toPublicJWK();
    }

    public String keyId() {
        return rsaKey.getKeyID();
    }

    private static KeyPair generate() {
        log.warn(
                "No coreledger.security.jwt-private-key set: generated a temporary signing key. Do not use this in production.");
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static KeyPair fromPem(String pem) {
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "")
                .replace("\\n", "")
                .replaceAll("\\s", "");
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) factory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            // An RSA private key also contains the public modulus and exponent, so we can rebuild the public key.
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | IllegalArgumentException | ClassCastException e) {
            throw new IllegalStateException("coreledger.security.jwt-private-key is not a valid PKCS#8 RSA key", e);
        }
    }

    private static String thumbprint(RSAPublicKey key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
