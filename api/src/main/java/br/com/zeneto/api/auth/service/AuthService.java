package br.com.zeneto.api.auth.service;

import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.shared.exception.InvalidCredentialsException;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Login com e-mail e senha.
 *
 * <p>Sem {@code @Transactional} de propósito: o BCrypt é lento e não deve segurar uma conexão do banco.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    /** Comparado quando o e-mail não existe, para que o tempo de resposta não revele isso. */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** @throws InvalidCredentialsException se o e-mail não existir, a senha não conferir ou o usuário estiver inativo */
    public LoginResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(User.normalizeEmail(request.email()));
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);

        if (found.isEmpty()) {
            log.atWarn().addKeyValue("reason", "unknown_email").log("Falha de autenticação");
            throw new InvalidCredentialsException();
        }
        User user = found.get();
        if (!passwordMatches || !user.isActive()) {
            try (MDC.MDCCloseable _ = MDC.putCloseable("userId", user.getId().toString())) {
                log.atWarn()
                        .addKeyValue("reason", passwordMatches ? "inactive_user" : "wrong_password")
                        .log("Falha de autenticação");
            }
            throw new InvalidCredentialsException();
        }
        return tokenService.issue(user);
    }
}
