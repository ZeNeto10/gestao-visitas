package br.com.zeneto.api.auth.controller;

import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = "Login e emissão do token de acesso")
public class AuthController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Autentica com e-mail e senha",
            description = "Retorna um JWT para o header Authorization: Bearer <token>.")
    @ApiResponse(responseCode = "200", description = "Token emitido")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:validation-error","title":"Dados inválidos",\
                            "status":400,"detail":"Um ou mais campos são inválidos.","instance":"/api/v1/auth/login",\
                            "timestamp":"2026-12-19T15:00:00Z",\
                            "errors":[{"field":"email","message":"deve ser um endereço de e-mail bem formado"}]}""")))
    @ApiResponse(responseCode = "401", description = "E-mail inexistente, senha incorreta ou usuário inativo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:invalid-credentials","title":"Credenciais inválidas",\
                            "status":401,"detail":"E-mail ou senha inválidos.","instance":"/api/v1/auth/login",\
                            "timestamp":"2026-12-19T15:00:00Z"}""")))
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
