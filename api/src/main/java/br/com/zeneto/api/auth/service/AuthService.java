package br.com.zeneto.api.auth.service;

import br.com.zeneto.api.auth.dto.CurrentUserResponse;
import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.InvalidCredentialsException;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.service.UserService;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Login com e-mail e senha, e dados de quem está logado.
 *
 * <p>Sem {@code @Transactional} de propósito: o BCrypt é lento e não deve segurar uma conexão do banco.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginRateLimiter rateLimiter;

    /** Comparado quando o e-mail não existe, para que o tempo de resposta não revele isso. */
    private final String dummyHash;

    AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService,
            LoginRateLimiter rateLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.rateLimiter = rateLimiter;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * @param ip endereço de quem fez a requisição
     * @throws InvalidCredentialsException se o e-mail não existir, a senha não conferir ou o usuário estiver inativo
     * @throws TooManyRequestsException se houver falhas demais; nesse caso, nem o banco nem a senha são consultados
     */
    public LoginResponse login(LoginRequest request, String ip) {
        String email = User.normalizeEmail(request.email());
        try {
            rateLimiter.reserve(email, ip);
        } catch (TooManyRequestsException ex) {
            log.atWarn().addKeyValue("reason", "rate_limited").log("Falha de autenticação");
            throw ex;
        }
        try {
            LoginResponse response = authenticate(email, request.password());
            rateLimiter.reset(email, ip);
            return response;
        } catch (InvalidCredentialsException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            rateLimiter.release(email, ip);
            throw ex;
        }
    }

    /**
     * Lê os dados do banco, e não do token: o perfil pode ter mudado depois do login.
     *
     * @throws ForbiddenActionException se o usuário não estiver mais ativo
     */
    public CurrentUserResponse findCurrentUser(UUID userId) {
        return userRepository.findById(userId)
                .filter(User::isActive)
                .map(user -> new CurrentUserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole()))
                .orElseThrow(() -> new ForbiddenActionException(UserService.NOT_ACTIVE_USER));
    }

    private LoginResponse authenticate(String email, String password) {
        Optional<User> found = userRepository.findByEmail(email);
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(password, hash);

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
