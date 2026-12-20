package br.com.zeneto.api.auth.service;

import br.com.zeneto.api.auth.dto.ChangePasswordRequest;
import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.service.UserService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Troca da própria senha.
 *
 * <p>Sem {@code @Transactional} de propósito: o BCrypt é lento e não deve segurar uma conexão do banco.
 */
@Service
public class PasswordService {

    static final String WRONG_CURRENT_PASSWORD = "A senha atual está incorreta.";
    static final String SAME_PASSWORD = "A nova senha deve ser diferente da atual.";

    private static final Logger log = LoggerFactory.getLogger(PasswordService.class);

    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter rateLimiter;

    PasswordService(UserRepository userRepository, UserService userService, PasswordEncoder passwordEncoder,
            LoginRateLimiter rateLimiter) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Os tokens já emitidos continuam válidos até expirar (ADR 0006).
     *
     * @param ip endereço de quem fez a requisição; as senhas atuais incorretas contam no mesmo limite do login
     * @throws ForbiddenActionException se o usuário não estiver mais ativo
     * @throws TooManyRequestsException se houver falhas demais; nesse caso, a senha não é verificada
     * @throws BusinessRuleException se a senha atual estiver incorreta ou a nova for igual a ela
     */
    public void change(UUID userId, ChangePasswordRequest request, String ip) {
        try (MDC.MDCCloseable _ = MDC.putCloseable("userId", userId.toString())) {
            User user = userRepository.findById(userId).filter(User::isActive).orElseThrow(() -> {
                logRefusal("inactive_user");
                return new ForbiddenActionException(UserService.NOT_ACTIVE_USER);
            });
            reserveAttempt(user.getEmail(), ip);
            if (!replacePassword(user, request, ip)) {
                logRefusal("wrong_password");
                throw new BusinessRuleException(WRONG_CURRENT_PASSWORD);
            }
            rateLimiter.reset(user.getEmail(), ip);
            log.info("Senha alterada");
        }
    }

    private void reserveAttempt(String email, String ip) {
        try {
            rateLimiter.reserve(email, ip);
        } catch (TooManyRequestsException ex) {
            logRefusal("rate_limited");
            throw ex;
        }
    }

    /**
     * Só a senha atual incorreta conta no limite: em qualquer outra recusa ou erro, a tentativa é devolvida.
     *
     * @return {@code false} se a senha atual estiver incorreta, inclusive por ter sido trocada durante a verificação
     */
    private boolean replacePassword(User user, ChangePasswordRequest request, String ip) {
        try {
            if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                return false;
            }
            if (request.newPassword().equals(request.currentPassword())) {
                throw new BusinessRuleException(SAME_PASSWORD);
            }
            return userService.replacePassword(user.getId(), user.getPasswordHash(),
                    passwordEncoder.encode(request.newPassword()));
        } catch (RuntimeException ex) {
            rateLimiter.release(user.getEmail(), ip);
            throw ex;
        }
    }

    private static void logRefusal(String reason) {
        log.atWarn().addKeyValue("reason", reason).log("Troca de senha recusada");
    }
}
