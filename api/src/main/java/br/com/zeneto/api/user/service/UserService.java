package br.com.zeneto.api.user.service;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.shared.persistence.StableOrder;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.PromoterDetailsResponse;
import br.com.zeneto.api.user.dto.PromoterResponse;
import br.com.zeneto.api.user.dto.ResetPasswordRequest;
import br.com.zeneto.api.user.dto.UpdateUserRequest;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.mapper.UserMapper;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.repository.UserSpecifications;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Gestão de usuários.
 *
 * <p>Toda alteração feita por um ADMIN confere no banco se quem a faz ainda é um ADMIN ativo: o token continua válido por um tempo
 * depois da desativação (ADR 0006).
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    static final String EMAIL_ALREADY_REGISTERED = "Já existe um usuário cadastrado com este e-mail.";
    static final String USER_NOT_FOUND = "Usuário não encontrado.";
    static final String PROMOTER_NOT_FOUND = "Promotor não encontrado.";

    public static final String NOT_ACTIVE_USER = "Seu usuário não está mais ativo.";

    static final String NOT_ACTIVE_ADMIN = "Seu usuário não está mais ativo como administrador.";
    static final String CANNOT_CHANGE_OWN_ROLE = "Você não pode alterar o próprio perfil de acesso.";
    static final String CANNOT_DEACTIVATE_SELF = "Você não pode desativar o próprio usuário.";
    static final String CANNOT_RESET_OWN_PASSWORD =
            "Para trocar a própria senha, use PATCH /api/v1/auth/password e informe a senha atual.";
    static final String CANNOT_ACTIVATE_SELF = "Você não pode reativar o próprio usuário.";

    private static final String EMAIL_CONSTRAINT = "uk_users_email";
    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final PromoterVisitCanceler visitCanceler;
    private final Clock clock;

    public UserService(UserRepository userRepository, UserMapper userMapper, PasswordEncoder passwordEncoder,
            PromoterVisitCanceler visitCanceler, Clock clock) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.visitCanceler = visitCanceler;
        this.clock = clock;
    }

    @Transactional
    public UserResponse create(CreateUserRequest request, UUID currentUserId) {
        requireActiveAdmin(currentUserId);
        UserResponse created = create(request);
        logChange("Usuário cadastrado", currentUserId, created.id());
        return created;
    }

    /** Sem autor: só para o primeiro ADMIN, criado na inicialização. */
    @Transactional
    public UserResponse create(CreateUserRequest request) {
        if (userRepository.existsByEmail(User.normalizeEmail(request.email()))) {
            throw new ConflictException(EMAIL_ALREADY_REGISTERED);
        }
        User user = User.create(
                request.name(),
                request.email(),
                passwordEncoder.encode(request.password()),
                request.role(),
                Instant.now(clock));
        try {
            return userMapper.toResponse(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException ex) {
            // Corrida entre requisições simultâneas com o mesmo e-mail: a constraint única decide.
            if (ConstraintViolations.isViolationOf(ex, EMAIL_CONSTRAINT)) {
                throw new ConflictException(EMAIL_ALREADY_REGISTERED);
            }
            throw ex;
        }
    }

    public Page<UserResponse> findAll(Pageable pageable) {
        return userRepository.findAll(StableOrder.of(pageable)).map(userMapper::toResponse);
    }

    /** @param name trecho do nome; nulo ou em branco para não filtrar */
    public Page<PromoterResponse> findPromoters(String name, boolean active, Pageable pageable) {
        Specification<User> specification = UserSpecifications.roleIs(Role.PROMOTER)
                .and(UserSpecifications.activeIs(active));
        if (StringUtils.hasText(name)) {
            specification = specification.and(UserSpecifications.nameContains(name));
        }
        return userRepository.findAll(specification, StableOrder.of(pageable)).map(userMapper::toPromoterResponse);
    }

    /** Um usuário de outro perfil é indistinguível de um inexistente. */
    public PromoterDetailsResponse findPromoterById(UUID id) {
        return userRepository.findById(id)
                .filter(user -> user.getRole() == Role.PROMOTER)
                .map(userMapper::toPromoterDetails)
                .orElseThrow(() -> new ResourceNotFoundException(PROMOTER_NOT_FOUND));
    }

    public UserResponse findById(UUID id) {
        return userRepository.findById(id).map(userMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND));
    }

    /**
     * Altera só os campos informados. Ninguém muda o próprio perfil, para não perder o acesso por engano. Quem deixa
     * de ser promotor tem as visitas agendadas de hoje em diante canceladas, na mesma transação.
     */
    @Transactional
    public UpdatedUserResponse update(UUID id, UpdateUserRequest request, UUID currentUserId) {
        User user = lockForChange(id, currentUserId);
        int canceledVisits = 0;
        if (request.role() != null && request.role() != user.getRole()) {
            rejectSelf(id, currentUserId, CANNOT_CHANGE_OWN_ROLE);
            boolean wasPromoter = user.getRole() == Role.PROMOTER;
            user.changeRole(request.role());
            if (wasPromoter) {
                canceledVisits = visitCanceler.cancelFutureVisitsOfPromoter(id);
            }
        }
        if (request.name() != null) {
            user.rename(request.name());
        }
        logChange("Usuário alterado", currentUserId, id);
        return userMapper.toUpdatedResponse(user, canceledVisits);
    }

    /**
     * Desativa o usuário e cancela as visitas dele agendadas de hoje em diante, na mesma transação.
     *
     * @return quantidade de visitas canceladas
     */
    @Transactional
    public int deactivate(UUID id, UUID currentUserId) {
        User user = lockForChange(id, currentUserId);
        rejectSelf(id, currentUserId, CANNOT_DEACTIVATE_SELF);
        user.deactivate();
        int canceledVisits = visitCanceler.cancelFutureVisitsOfPromoter(id);
        logChange("Usuário desativado", currentUserId, id);
        return canceledVisits;
    }

    /** Não restaura as visitas canceladas pela desativação. */
    @Transactional
    public void activate(UUID id, UUID currentUserId) {
        User user = lockForChange(id, currentUserId);
        rejectSelf(id, currentUserId, CANNOT_ACTIVATE_SELF);
        user.activate();
        logChange("Usuário reativado", currentUserId, id);
    }

    /**
     * Redefine a senha de outro usuário, ativo ou não. A própria exige a senha atual, para que um token roubado de um
     * ADMIN não baste para tomar a conta dele.
     */
    @Transactional
    public void resetPassword(UUID id, ResetPasswordRequest request, UUID currentUserId) {
        User user = lockForChange(id, currentUserId);
        rejectSelf(id, currentUserId, CANNOT_RESET_OWN_PASSWORD);
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        logChange("Senha redefinida", currentUserId, id);
    }

    /**
     * Grava a nova senha só se a atual ainda for a que foi verificada. A verificação acontece antes, fora da
     * transação, e nesse intervalo outra requisição pode ter trocado a senha.
     *
     * @return {@code false} se a senha tiver mudado desde a verificação; nesse caso, nada é alterado
     */
    @Transactional
    public boolean replacePassword(UUID id, String verifiedHash, String newHash) {
        User user = userRepository.findByIdForUpdate(id).filter(User::isActive)
                .orElseThrow(() -> new ForbiddenActionException(NOT_ACTIVE_USER));
        if (!user.getPasswordHash().equals(verifiedHash)) {
            return false;
        }
        user.changePasswordHash(newHash);
        return true;
    }

    /**
     * Bloqueia quem altera e quem é alterado até o fim da transação. Como ninguém remove a si mesmo, quem altera
     * continua sendo um ADMIN ativo, e a plataforma nunca fica sem nenhum. A ordem por id evita que dois ADMINs
     * alterando um ao outro esperem um pelo outro para sempre.
     */
    private User lockForChange(UUID id, UUID currentUserId) {
        Optional<User> user;
        if (currentUserId.compareTo(id) < 0) {
            requireActiveAdmin(currentUserId);
            user = userRepository.findByIdForUpdate(id);
        } else {
            user = userRepository.findByIdForUpdate(id);
            requireActiveAdmin(currentUserId);
        }
        return user.orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND));
    }

    private void requireActiveAdmin(UUID userId) {
        userRepository.findByIdForShare(userId)
                .filter(User::isActive)
                .filter(user -> user.getRole() == Role.ADMIN)
                .orElseThrow(() -> {
                    log.atWarn().addKeyValue("userId", userId).log("Gestão de usuários recusada: ADMIN inativo");
                    return new ForbiddenActionException(NOT_ACTIVE_ADMIN);
                });
    }

    /** Só os ids: nome e e-mail são dados pessoais. */
    private static void logChange(String message, UUID currentUserId, UUID changedUserId) {
        log.atInfo().addKeyValue("userId", currentUserId).addKeyValue("changedUserId", changedUserId).log(message);
    }

    private static void rejectSelf(UUID id, UUID currentUserId, String message) {
        if (id.equals(currentUserId)) {
            throw new BusinessRuleException(message);
        }
    }
}
