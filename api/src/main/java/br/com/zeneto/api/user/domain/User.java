package br.com.zeneto.api.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UuidGenerator;

/**
 * Usuário da plataforma.
 *
 * <p>O id (UUID v7) é gerado pelo Hibernate no {@code persist}: como ele é nulo até lá, o Spring Data
 * trata a entidade como nova e faz {@code INSERT} direto, sem {@code SELECT} prévio.
 *
 * <p>{@code @DynamicUpdate} grava só as colunas alteradas: sem isso, renomear um usuário poderia desfazer uma
 * desativação simultânea.
 */
@Entity
@DynamicUpdate
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {
        // exigido pelo JPA
    }

    private User(String name, String email, String passwordHash, Role role, Instant createdAt) {
        this.name = name.trim();
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = true;
        this.createdAt = createdAt;
    }

    /**
     * Cria um usuário ativo.
     *
     * @param passwordHash senha já codificada (nunca em texto puro)
     */
    public static User create(String name, String email, String passwordHash, Role role, Instant createdAt) {
        return new User(name, email, passwordHash, role, createdAt);
    }

    /** Forma canônica do e-mail: sem espaços nas pontas e em minúsculas. */
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public void rename(String newName) {
        this.name = newName.trim();
    }

    public void changeRole(Role newRole) {
        this.role = newRole;
    }

    /** @param newPasswordHash senha já codificada (nunca em texto puro) */
    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public void activate() {
        this.active = true;
    }

    /** Impede novos logins; um token já emitido continua válido até expirar (ADR 0006). */
    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
