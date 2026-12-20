package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(JwtConfig.class)
            .withPropertyValues("app.security.jwt.expiration=1h");

    @Test
    void shouldGenerateKeyPairWhenProfileIsDevOrTest() {
        contextRunner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertThat(context).hasSingleBean(KeyPair.class).hasBean("generatedJwtKeyPair"));
        contextRunner.withPropertyValues("spring.profiles.active=test")
                .run(context -> assertThat(context).hasSingleBean(KeyPair.class).hasBean("generatedJwtKeyPair"));
    }

    @Test
    void shouldFailStartupWhenPrivateKeyIsMissingInProd() {
        contextRunner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThat(context).getFailure().rootCause()
                        .hasMessageContaining("Defina a variável de ambiente JWT_PRIVATE_KEY"));
    }

    @Test
    void shouldNeverGenerateKeysWhenProdIsCombinedWithDev() {
        contextRunner.withPropertyValues("spring.profiles.active=prod,dev")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldFailStartupWhenExpirationIsNotPositive() {
        contextRunner.withPropertyValues("spring.profiles.active=test", "app.security.jwt.expiration=0s")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldDerivePublicKeyFromPrivateKeyWithRealOrEscapedLineBreaks() throws Exception {
        KeyPair original = generate(2048);
        String pem = toPem(original);

        assertThat(JwtConfig.parseKeyPair(pem).getPublic()).isEqualTo(original.getPublic());
        assertThat(JwtConfig.parseKeyPair(pem.replace("\n", "\\n")).getPublic()).isEqualTo(original.getPublic());
    }

    @Test
    void shouldRejectInvalidPrivateKeyWithoutLeakingItsContent() {
        String invalid = "-----BEGIN PRIVATE KEY-----\nc2VncmVkbw==\n-----END PRIVATE KEY-----";

        assertThatThrownBy(() -> JwtConfig.parseKeyPair(invalid))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_PRIVATE_KEY não contém uma chave privada RSA válida")
                .hasMessageNotContaining("c2VncmVkbw")
                .hasNoCause();
        assertThatThrownBy(() -> JwtConfig.parseKeyPair("texto qualquer"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("texto qualquer")
                .hasNoCause();
    }

    @Test
    void shouldRejectPrivateKeySmallerThan2048Bits() throws Exception {
        String pem = toPem(generate(1024));

        assertThatThrownBy(() -> JwtConfig.parseKeyPair(pem)).hasMessageContaining("no mínimo 2048 bits");
    }

    @Test
    void shouldNotExposePrivateKeyInToString() {
        assertThat(new JwtProperties(Duration.ofHours(1), "chave-secreta")).asString().doesNotContain("chave-secreta");
    }

    private static KeyPair generate(int size) throws NoSuchAlgorithmException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(size);
        return generator.generateKeyPair();
    }

    private static String toPem(KeyPair keyPair) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }
}
