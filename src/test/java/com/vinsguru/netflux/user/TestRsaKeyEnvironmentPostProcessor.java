package com.vinsguru.netflux.user;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.Map;

public class TestRsaKeyEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final KeyPair KEY_PAIR = generateKeyPair();
    private static final Path PRIVATE_KEY_PATH = Path.of("target", "test-keys", "private.pem");

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) KEY_PAIR.getPublic();
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        writePrivateKeyPem();
        environment.getPropertySources()
                .addFirst(new MapPropertySource("test-rsa-key",
                        Map.of("rsa.private-key", PRIVATE_KEY_PATH.toAbsolutePath().toString())));
    }

    private static void writePrivateKeyPem() {
        var encoder = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII));
        var pem = "-----BEGIN PRIVATE KEY-----\n"
                + encoder.encodeToString(KEY_PAIR.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        try {
            Files.createDirectories(PRIVATE_KEY_PATH.getParent());
            Files.writeString(PRIVATE_KEY_PATH, pem, StandardCharsets.US_ASCII);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to write test RSA private key", ex);
        }
    }

    private static KeyPair generateKeyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("RSA algorithm not available", ex);
        }
    }
}
