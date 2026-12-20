package br.com.zeneto.api.auth.controller;

import br.com.zeneto.api.auth.dto.ChangePasswordRequest;
import br.com.zeneto.api.auth.dto.CurrentUserResponse;
import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.auth.service.AuthService;
import br.com.zeneto.api.auth.service.PasswordService;
import br.com.zeneto.api.shared.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = "Login, dados do usuário logado e troca da própria senha")
public class AuthController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final AuthService authService;
    private final PasswordService passwordService;

    public AuthController(AuthService authService, PasswordService passwordService) {
        this.authService = authService;
        this.passwordService = passwordService;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Autentica com e-mail e senha",
            description = "Retorna um JWT para o header Authorization: Bearer <token>. Falhas seguidas bloqueiam novas "
                    + "tentativas por alguns minutos.")
    @ApiResponse(responseCode = "200", description = "Token emitido")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"email","message":"deve ser um endereço de e-mail bem formado"}]}""")))
    @ApiResponse(responseCode = "401", description = "E-mail inexistente, senha incorreta ou usuário inativo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"type":"urn:gestao-visitas:problem:invalid-credentials",\
                            "title":"Credenciais inválidas",\
                            "detail":"E-mail ou senha inválidos."}""")))
    @ApiResponse(responseCode = "429", description = "Muitas senhas incorretas em pouco tempo, no login ou na troca de senha",
            headers = @Header(name = HttpHeaders.RETRY_AFTER, description = "Segundos até poder tentar de novo",
                    schema = @Schema(type = "integer", example = "840")),
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Muitas tentativas. Aguarde e tente novamente."}""")))
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authService.login(request, httpRequest.getRemoteAddr());
    }

    @GetMapping("/me")
    @Operation(summary = "Consulta o usuário logado",
            description = "Para qualquer perfil. Os dados vêm do banco: se o perfil for diferente do que está no token, "
                    + "ele mudou depois do login, e as permissões novas só valem em um novo login.")
    @ApiResponse(responseCode = "200", description = "Dados do usuário logado")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Usuário desativado depois da emissão do token",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo."}""")))
    public CurrentUserResponse me(@CurrentUserId UUID currentUserId) {
        return authService.findCurrentUser(currentUserId);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Troca a própria senha",
            description = "Para qualquer perfil. Os tokens já emitidos continuam válidos até expirar. Senhas atuais "
                    + "incorretas contam no mesmo limite de tentativas do login.")
    @ApiResponse(responseCode = "204", description = "Senha trocada")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"newPassword","message":"deve ter no mínimo 8 caracteres"}]}""")))
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Usuário desativado depois da emissão do token",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo."}""")))
    @ApiResponse(responseCode = "422", description = "Senha atual incorreta, ou nova senha igual à atual",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"A senha atual está incorreta."}""")))
    @ApiResponse(responseCode = "429", description = "Muitas senhas incorretas em pouco tempo, na troca ou no login",
            headers = @Header(name = HttpHeaders.RETRY_AFTER, description = "Segundos até poder tentar de novo",
                    schema = @Schema(type = "integer", example = "840")),
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Muitas tentativas. Aguarde e tente novamente."}""")))
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request, @CurrentUserId UUID currentUserId,
            HttpServletRequest httpRequest) {
        passwordService.change(currentUserId, request, httpRequest.getRemoteAddr());
    }
}
