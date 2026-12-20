package br.com.zeneto.api.user.service;

import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.CreateUserRequest;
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

    private static final String EMAIL_CONSTRAINT = "uk_users_email";

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public UserService(UserRepository userRepository, UserMapper userMapper, PasswordEncoder passwordEncoder,
            Clock clock) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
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
        return userRepository.findAll(pageable).map(userMapper::toResponse);
    }

    public UserResponse findById(UUID id) {
        return userRepository.findById(id)
                .map(userMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND));
    }
}
