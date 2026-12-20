package br.com.zeneto.api.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.UpdateUserRequest;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.mapper.UserMapper;
import br.com.zeneto.api.user.repository.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:00:00Z");
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final CreateUserRequest REQUEST =
            new CreateUserRequest("Maria Souza", " Maria.Souza@Example.com ", "S3nh@Forte", Role.PROMOTER);

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PromoterVisitCanceler visitCanceler;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, new UserMapper(), passwordEncoder,
                visitCanceler, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateUserWithEncodedPasswordNormalizedEmailAndClockInstant() {
        when(userRepository.existsByEmail("maria.souza@example.com")).thenReturn(false);
        when(passwordEncoder.encode("S3nh@Forte")).thenReturn("{bcrypt}hash");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.create(REQUEST);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("maria.souza@example.com");
        assertThat(response.email()).isEqualTo("maria.souza@example.com");
        assertThat(response.role()).isEqualTo(Role.PROMOTER);
        assertThat(response.active()).isTrue();
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void shouldRejectCreationWhenEmailIsAlreadyRegistered() {
        when(userRepository.existsByEmail("maria.souza@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage(UserService.EMAIL_ALREADY_REGISTERED);
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldTranslateUniqueConstraintRaceIntoConflict() {
        when(userRepository.existsByEmail("maria.souza@example.com")).thenReturn(false);
        when(passwordEncoder.encode("S3nh@Forte")).thenReturn("{bcrypt}hash");
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(violationOf("uk_users_email"));

        assertThatThrownBy(() -> userService.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage(UserService.EMAIL_ALREADY_REGISTERED);
    }

    @Test
    void shouldNotReportDuplicateEmailWhenAnotherConstraintIsViolated() {
        DataIntegrityViolationException otherViolation = violationOf("ck_users_role");
        when(passwordEncoder.encode("S3nh@Forte")).thenReturn("{bcrypt}hash");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(otherViolation);

        assertThatThrownBy(() -> userService.create(REQUEST)).isSameAs(otherViolation);
    }

    @Test
    void shouldMapPageOfUsersToResponses() {
        PageRequest pageable = PageRequest.of(0, 20);
        User user = User.create("Ana", "ana@example.com", "{bcrypt}hash", Role.ADMIN, NOW);
        when(userRepository.findAll(PageRequest.of(0, 20, Sort.by("id")))).thenReturn(new PageImpl<>(List.of(user), pageable, 1));

        Page<UserResponse> page = userService.findAll(pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).extracting(UserResponse::email).containsExactly("ana@example.com");
    }

    @Test
    void shouldReturnUserWhenIdExists() {
        UUID id = UUID.randomUUID();
        User user = User.create("Ana", "ana@example.com", "{bcrypt}hash", Role.SUPERVISOR, NOW);
        when(userRepository.findById(id)).thenReturn(Optional.of(user));

        assertThat(userService.findById(id).role()).isEqualTo(Role.SUPERVISOR);
    }

    @Test
    void shouldThrowNotFoundWhenUserDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(UserService.USER_NOT_FOUND);
    }

    @Test
    void shouldUpdateOnlyProvidedFields() {
        User user = existingUser(Role.PROMOTER);

        assertThat(userService.update(USER_ID, new UpdateUserRequest("Ana Lima", null), ADMIN_ID))
                .extracting(UpdatedUserResponse::name, UpdatedUserResponse::role).containsExactly("Ana Lima", Role.PROMOTER);
        assertThat(userService.update(USER_ID, new UpdateUserRequest(null, Role.SUPERVISOR), ADMIN_ID))
                .extracting(UpdatedUserResponse::name, UpdatedUserResponse::role).containsExactly("Ana Lima", Role.SUPERVISOR);
        assertThat(user.getRole()).isEqualTo(Role.SUPERVISOR);
    }

    @Test
    void shouldRejectChangingOwnRoleWithoutApplyingAnyChange() {
        User self = existingUser(Role.ADMIN);

        assertThatThrownBy(() ->
                userService.update(USER_ID, new UpdateUserRequest("Outro Nome", Role.PROMOTER), USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_CHANGE_OWN_ROLE);
        assertThat(self.getRole()).isEqualTo(Role.ADMIN);
        assertThat(self.getName()).isEqualTo("Ana");
    }

    @Test
    void shouldAllowRenamingSelfWhenRoleIsUnchanged() {
        existingUser(Role.ADMIN);

        assertThat(userService.update(USER_ID, new UpdateUserRequest("Ana Lima", Role.ADMIN), USER_ID).name())
                .isEqualTo("Ana Lima");
    }

    @Test
    void shouldCancelVisitsOnlyWhenUserStopsBeingPromoter() {
        existingUser(Role.PROMOTER);
        when(visitCanceler.cancelFutureVisitsOfPromoter(USER_ID)).thenReturn(2);

        assertThat(canceledVisitsWhenUpdating("Ana Lima", null)).isZero();
        assertThat(canceledVisitsWhenUpdating(null, Role.PROMOTER)).isZero();
        assertThat(canceledVisitsWhenUpdating(null, Role.SUPERVISOR)).isEqualTo(2);
        assertThat(canceledVisitsWhenUpdating(null, Role.ADMIN)).isZero();
        assertThat(canceledVisitsWhenUpdating(null, Role.PROMOTER)).isZero();
        verify(visitCanceler).cancelFutureVisitsOfPromoter(USER_ID);
    }

    @Test
    void shouldDeactivateAndActivateAnotherUser() {
        User user = existingUser(Role.PROMOTER);

        when(visitCanceler.cancelFutureVisitsOfPromoter(USER_ID)).thenReturn(3);

        assertThat(userService.deactivate(USER_ID, ADMIN_ID)).isEqualTo(3);
        assertThat(user.isActive()).isFalse();

        userService.activate(USER_ID, ADMIN_ID);
        assertThat(user.isActive()).isTrue();
    }

    @Test
    void shouldRejectDeactivatingOrActivatingSelf() {
        assertThatThrownBy(() -> userService.deactivate(USER_ID, USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_DEACTIVATE_SELF);
        assertThatThrownBy(() -> userService.activate(USER_ID, USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_ACTIVATE_SELF);
    }

    private int canceledVisitsWhenUpdating(String name, Role role) {
        return userService.update(USER_ID, new UpdateUserRequest(name, role), ADMIN_ID).canceledVisits();
    }

    private User existingUser(Role role) {
        User user = User.create("Ana", "ana@example.com", "{bcrypt}hash", role, NOW);
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
        return user;
    }

    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("erro",
                new ConstraintViolationException("erro", new SQLException(), constraint));
    }
}
