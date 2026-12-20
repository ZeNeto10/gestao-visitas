package br.com.zeneto.api.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.ResetPasswordRequest;
import br.com.zeneto.api.user.dto.UpdateUserRequest;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.mapper.UserMapper;
import br.com.zeneto.api.user.repository.UserRepository;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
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

    private static final ResetPasswordRequest RESET = new ResetPasswordRequest("N0va@Senha");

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
        existingAdmin(ADMIN_ID);
    }

    @Test
    void shouldCreateUserWithEncodedPasswordNormalizedEmailAndClockInstant() {
        when(userRepository.existsByEmail("maria.souza@example.com")).thenReturn(false);
        when(passwordEncoder.encode("S3nh@Forte")).thenReturn("{bcrypt}hash");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.create(REQUEST, ADMIN_ID);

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

        assertThatThrownBy(() -> userService.create(REQUEST, ADMIN_ID))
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

        assertThatThrownBy(() -> userService.create(REQUEST, ADMIN_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage(UserService.EMAIL_ALREADY_REGISTERED);
    }

    @Test
    void shouldNotReportDuplicateEmailWhenAnotherConstraintIsViolated() {
        DataIntegrityViolationException otherViolation = violationOf("ck_users_role");
        when(passwordEncoder.encode("S3nh@Forte")).thenReturn("{bcrypt}hash");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(otherViolation);

        assertThatThrownBy(() -> userService.create(REQUEST, ADMIN_ID)).isSameAs(otherViolation);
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
        User self = existingAdmin(USER_ID);

        assertThatThrownBy(() ->
                userService.update(USER_ID, new UpdateUserRequest("Outro Nome", Role.PROMOTER), USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_CHANGE_OWN_ROLE);
        assertThat(self.getRole()).isEqualTo(Role.ADMIN);
        assertThat(self.getName()).isEqualTo("Ana");
    }

    @Test
    void shouldAllowRenamingSelfWhenRoleIsUnchanged() {
        existingAdmin(USER_ID);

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
        existingAdmin(USER_ID);

        assertThatThrownBy(() -> userService.deactivate(USER_ID, USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_DEACTIVATE_SELF);
        assertThatThrownBy(() -> userService.activate(USER_ID, USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_ACTIVATE_SELF);
    }

    @Test
    void shouldRejectEveryChangeWhenActorIsNoLongerAnActiveAdmin() {
        User target = existingUser(Role.PROMOTER);

        existingAdmin(ADMIN_ID).deactivate();
        assertEveryChangeIsForbidden();

        existingAdmin(ADMIN_ID).changeRole(Role.SUPERVISOR);
        assertEveryChangeIsForbidden();

        when(userRepository.findByIdForShare(ADMIN_ID)).thenReturn(Optional.empty());
        assertEveryChangeIsForbidden();

        assertThat(target).extracting(User::getName, User::getRole, User::isActive)
                .containsExactly("Ana", Role.PROMOTER, true);
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(visitCanceler);
    }

    @Test
    void shouldLockUsersInIdOrderWhoeverMakesTheChange() {
        UUID lower = new UUID(1, 0);
        UUID higher = new UUID(2, 0);
        existingAdmin(lower);
        existingAdmin(higher);

        userService.activate(higher, lower);
        InOrder actorFirst = inOrder(userRepository);
        actorFirst.verify(userRepository).findByIdForShare(lower);
        actorFirst.verify(userRepository).findByIdForUpdate(higher);

        userService.activate(lower, higher);
        InOrder targetFirst = inOrder(userRepository);
        targetFirst.verify(userRepository).findByIdForUpdate(lower);
        targetFirst.verify(userRepository).findByIdForShare(higher);
    }

    @Test
    void shouldLogOnlyTheIdsOfWhoChangedAndWhoWasChanged() {
        existingUser(Role.PROMOTER);
        Logger logger = (Logger) LoggerFactory.getLogger(UserService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            userService.update(USER_ID, new UpdateUserRequest("Ana Lima", null), ADMIN_ID);
            userService.deactivate(USER_ID, ADMIN_ID);
            userService.activate(USER_ID, ADMIN_ID);
            userService.resetPassword(USER_ID, RESET, ADMIN_ID);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
                .containsExactly("Usuário alterado", "Usuário desativado", "Usuário reativado", "Senha redefinida");
        assertThat(appender.list).allSatisfy(event -> assertThat(event.getKeyValuePairs())
                .extracting(pair -> pair.key, pair -> pair.value)
                .containsExactly(tuple("userId", ADMIN_ID), tuple("changedUserId", USER_ID)));
    }

    @Test
    void shouldResetPasswordOfAnotherUserButNotOwn() {
        User user = existingUser(Role.PROMOTER);
        when(passwordEncoder.encode("N0va@Senha")).thenReturn("{bcrypt}novo");

        userService.resetPassword(USER_ID, RESET, ADMIN_ID);
        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}novo");

        User self = existingAdmin(ADMIN_ID);
        assertThatThrownBy(() -> userService.resetPassword(ADMIN_ID, RESET, ADMIN_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(UserService.CANNOT_RESET_OWN_PASSWORD);
        assertThat(self.getPasswordHash()).isEqualTo("{bcrypt}hash");
    }

    @Test
    void shouldReplacePasswordOnlyWhenVerifiedHashIsStillCurrent() {
        User user = existingUser(Role.PROMOTER);

        assertThat(userService.replacePassword(USER_ID, "{bcrypt}antigo", "{bcrypt}novo")).isFalse();
        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}hash");

        assertThat(userService.replacePassword(USER_ID, "{bcrypt}hash", "{bcrypt}novo")).isTrue();
        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}novo");
    }

    @Test
    void shouldNotReplacePasswordOfInactiveUser() {
        User user = existingUser(Role.PROMOTER);
        user.deactivate();

        assertThatThrownBy(() -> userService.replacePassword(USER_ID, "{bcrypt}hash", "{bcrypt}novo"))
                .isInstanceOf(ForbiddenActionException.class)
                .hasMessage(UserService.NOT_ACTIVE_USER);
        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}hash");
    }

    private void assertEveryChangeIsForbidden() {
        assertForbidden(() -> userService.create(REQUEST, ADMIN_ID));
        assertForbidden(() -> userService.update(USER_ID, new UpdateUserRequest("Outro", Role.ADMIN), ADMIN_ID));
        assertForbidden(() -> userService.deactivate(USER_ID, ADMIN_ID));
        assertForbidden(() -> userService.activate(USER_ID, ADMIN_ID));
        assertForbidden(() -> userService.resetPassword(USER_ID, RESET, ADMIN_ID));
    }

    private static void assertForbidden(ThrowingCallable change) {
        assertThatThrownBy(change).isInstanceOf(ForbiddenActionException.class)
                .hasMessage(UserService.NOT_ACTIVE_ADMIN);
    }

    private int canceledVisitsWhenUpdating(String name, Role role) {
        return userService.update(USER_ID, new UpdateUserRequest(name, role), ADMIN_ID).canceledVisits();
    }

    private User existingUser(Role role) {
        return existing(USER_ID, role);
    }

    private User existingAdmin(UUID id) {
        return existing(id, Role.ADMIN);
    }

    private User existing(UUID id, Role role) {
        User user = User.create("Ana", "ana@example.com", "{bcrypt}hash", role, NOW);
        lenient().when(userRepository.findByIdForShare(id)).thenReturn(Optional.of(user));
        lenient().when(userRepository.findByIdForUpdate(id)).thenReturn(Optional.of(user));
        return user;
    }

    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("erro",
                new ConstraintViolationException("erro", new SQLException(), constraint));
    }
}
