package br.com.zeneto.api.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.config.FirstAdminProperties;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.ResetPasswordRequest;
import org.junit.jupiter.api.Test;

/** Garante que DTOs e configurações não levem segredos para os logs. */
class CredentialsToStringTest {

    @Test
    void shouldNotExposePasswordOrTokenInToString() {
        assertThat(new LoginRequest("maria@example.com", "S3nh@Forte")).asString().doesNotContain("S3nh@Forte");
        assertThat(new ChangePasswordRequest("S3nh@Forte", "N0va@Senha")).asString()
                .doesNotContain("S3nh@Forte", "N0va@Senha");
        assertThat(new CreateUserRequest("Maria", "maria@example.com", "S3nh@Forte", Role.PROMOTER)).asString()
                .doesNotContain("S3nh@Forte");
        assertThat(new ResetPasswordRequest("S3nh@Forte")).asString().doesNotContain("S3nh@Forte");
        assertThat(new FirstAdminProperties("Ana", "ana@example.com", "S3nh@Forte")).asString()
                .doesNotContain("S3nh@Forte");
        assertThat(new LoginResponse("token-secreto", "Bearer", 3600)).asString().doesNotContain("token-secreto");
    }
}
