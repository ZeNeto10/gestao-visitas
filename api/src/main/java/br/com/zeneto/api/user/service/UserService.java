package br.com.zeneto.api.user.service;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.shared.persistence.StableOrder;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.UpdateUserRequest;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.mapper.UserMapper;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    static final String EMAIL_ALREADY_REGISTERED = "Já existe um usuário cadastrado com este e-mail.";
    static final String USER_NOT_FOUND = "Usuário não encontrado.";

    static final String CANNOT_CHANGE_OWN_ROLE = "Você não pode alterar o próprio perfil de acesso.";
    static final String CANNOT_DEACTIVATE_SELF = "Você não pode desativar o próprio usuário.";
    static final String CANNOT_ACTIVATE_SELF = "Você não pode reativar o próprio usuário.";

    private static final String EMAIL_CONSTRAINT = "uk_users_email";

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

    public UserResponse findById(UUID id) {
        return userMapper.toResponse(getUser(id));
    }

    /**
     * Altera só os campos informados. Ninguém muda o próprio perfil, para não perder o acesso por engano. Quem deixa
     * de ser promotor tem as visitas agendadas de hoje em diante canceladas, na mesma transação.
     */
    @Transactional
    public UpdatedUserResponse update(UUID id, UpdateUserRequest request, UUID currentUserId) {
        User user = getUserForUpdate(id);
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
        return userMapper.toUpdatedResponse(user, canceledVisits);
    }

    /**
     * Desativa o usuário e cancela as visitas dele agendadas de hoje em diante, na mesma transação.
     *
     * @return quantidade de visitas canceladas
     */
    @Transactional
    public int deactivate(UUID id, UUID currentUserId) {
        rejectSelf(id, currentUserId, CANNOT_DEACTIVATE_SELF);
        getUserForUpdate(id).deactivate();
        return visitCanceler.cancelFutureVisitsOfPromoter(id);
    }

    /**
     * A restrição impede que um ADMIN desativado se reative com um token ainda não expirado. Não restaura as visitas
     * canceladas pela desativação.
     */
    @Transactional
    public void activate(UUID id, UUID currentUserId) {
        rejectSelf(id, currentUserId, CANNOT_ACTIVATE_SELF);
        getUser(id).activate();
    }

    private User getUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND));
    }

    private User getUserForUpdate(UUID id) {
        return userRepository.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND));
    }

    private static void rejectSelf(UUID id, UUID currentUserId, String message) {
        if (id.equals(currentUserId)) {
            throw new BusinessRuleException(message);
        }
    }
}
