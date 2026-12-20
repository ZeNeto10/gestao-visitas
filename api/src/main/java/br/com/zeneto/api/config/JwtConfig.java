package br.com.zeneto.api.config;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Emissão e validação de JWT com RS256.
 *
 * <p>Em {@code dev} e {@code test} o par de chaves é gerado na inicialização, então reiniciar a aplicação
 * invalida os tokens emitidos. Em qualquer outro caso, a chave privada é obrigatória.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    private static final String LOCAL_PROFILES = "(dev | test) & !prod";
    private static final int KEY_SIZE = 2048;

    @Bean
    @Profile(LOCAL_PROFILES)
    KeyPair generatedJwtKeyPair() throws GeneralSecurityException {
        log.warn("Chaves JWT geradas na inicialização: os tokens deixam de valer quando a aplicação reiniciar");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(KEY_SIZE);
        return generator.generateKeyPair();
    }

    @Bean
    @Profile("!(" + LOCAL_PROFILES + ")")
    KeyPair configuredJwtKeyPair(JwtProperties properties) {
        return parseKeyPair(properties.privateKey());
    }

    @Bean
    JwtEncoder jwtEncoder(KeyPair jwtKeyPair) {
        return NimbusJwtEncoder
                .withKeyPair((RSAPublicKey) jwtKeyPair.getPublic(), (RSAPrivateKey) jwtKeyPair.getPrivate())
                .algorithm(SignatureAlgorithm.RS256)
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(KeyPair jwtKeyPair) {
        return NimbusJwtDecoder
                .withPublicKey((RSAPublicKey) jwtKeyPair.getPublic())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
    }

    /**
     * Lê a chave privada e deriva dela a pública, o que elimina o risco de configurar um par que não combina.
     * Aceita quebras de linha reais ou escapadas ({@code \\n}), comuns em variáveis de ambiente.
     */
    static KeyPair parseKeyPair(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException("Defina a variável de ambiente JWT_PRIVATE_KEY com uma chave privada RSA em PEM (PKCS#8).");
        }
        try {
            byte[] content = pem.replace("\\n", "\n").getBytes(StandardCharsets.UTF_8);
            RSAPrivateCrtKey privateKey =
                    (RSAPrivateCrtKey) RsaKeyConverters.pkcs8().convert(new ByteArrayInputStream(content));
            if (privateKey.getModulus().bitLength() < KEY_SIZE) {
                throw new IllegalStateException("A chave em JWT_PRIVATE_KEY deve ter no mínimo " + KEY_SIZE + " bits.");
            }
            RSAPublicKeySpec publicKeySpec =
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent());
            return new KeyPair(KeyFactory.getInstance("RSA").generatePublic(publicKeySpec), privateKey);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            // Sem a causa: a mensagem original pode conter trechos do valor configurado.
            throw new IllegalStateException("JWT_PRIVATE_KEY não contém uma chave privada RSA válida em PEM (PKCS#8).");
        }
    }
}
