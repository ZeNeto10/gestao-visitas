package br.com.zeneto.api.user.bootstrap;

import br.com.zeneto.api.config.FirstAdminProperties;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.service.UserService;
import jakarta.validation.Validator;
import java.util.Locale;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Cria o primeiro ADMIN em produção, a partir de variáveis de ambiente, quando não existe nenhum.
 *
 * <p>Sem isso, um banco vazio ficaria inacessível: só um ADMIN cadastra usuários. Roda antes de o servidor aceitar
 * requisições, então uma falha impede a aplicação de subir.
 */
@Component
@Profile("prod")
@EnableConfigurationProperties(FirstAdminProperties.class)
class FirstAdminInitializer implements SmartInitializingSingleton {

    static final String EMAIL_IN_USE = "Não existe nenhum usuário ADMIN, e o e-mail em ADMIN_EMAIL já pertence a um "
            + "usuário com outro perfil. Ele não foi alterado.";
    static final String INVALID_VARIABLES =
            "Não existe nenhum usuário ADMIN, e as variáveis para criar o primeiro estão ausentes ou inválidas:";

    private static final Logger log = LoggerFactory.getLogger(FirstAdminInitializer.class);
    private static final Locale PORTUGUESE = Locale.of("pt", "BR");

    private final UserRepository userRepository;
    private final UserService userService;
    private final Validator validator;
    private final FirstAdminProperties properties;

    FirstAdminInitializer(UserRepository userRepository, UserService userService, Validator validator,
            FirstAdminProperties properties) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.validator = validator;
        this.properties = properties;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        CreateUserRequest request = new CreateUserRequest(blankToNull(properties.name()),
                blankToNull(properties.email()), blankToNull(properties.password()), Role.ADMIN);
        validate(request);
        try {
            UserResponse admin = userService.create(request);
            log.atInfo().addKeyValue("userId", admin.id()).log("Primeiro ADMIN criado");
        } catch (ConflictException _) {
            // Outra instância, subindo ao mesmo tempo, pode ter criado o mesmo ADMIN
            if (!userRepository.existsByRole(Role.ADMIN)) {
                throw new FirstAdminException(EMAIL_IN_USE);
            }
        }
    }

    /** As mesmas regras do cadastro pela API. As mensagens citam a variável, nunca o valor. */
    private void validate(CreateUserRequest request) {
        // Na inicialização não há requisição para definir o idioma, e as mensagens sairiam no idioma da JVM
        LocaleContextHolder.setLocale(PORTUGUESE);
        try {
            String problems = validator.validate(request).stream()
                    .map(violation -> "  - ADMIN_" + violation.getPropertyPath().toString().toUpperCase(Locale.ROOT)
                            + ": " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("\n"));
            if (!problems.isEmpty()) {
                throw new FirstAdminException(INVALID_VARIABLES + "\n" + problems);
            }
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    static class FirstAdminException extends IllegalStateException {

        FirstAdminException(String message) {
            super(message);
        }
    }
}
