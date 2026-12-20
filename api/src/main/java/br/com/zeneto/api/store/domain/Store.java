package br.com.zeneto.api.store.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UuidGenerator;

/**
 * Loja visitada pelos promotores. Nunca é excluída fisicamente, apenas desativada.
 *
 * <p>{@code @DynamicUpdate} grava só as colunas alteradas: sem isso, editar uma loja poderia desfazer uma
 * desativação simultânea.
 */
@Entity
@DynamicUpdate
@Table(name = "stores")
public class Store {

    public static final int MIN_CHECK_IN_RADIUS_METERS = 50;
    public static final int MAX_CHECK_IN_RADIUS_METERS = 1000;

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 200)
    private String address;

    @Column(nullable = false, length = 100)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 2)
    private BrazilianState state;

    @Column(nullable = false, length = 60)
    private String region;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    /** Nulo usa o padrão da aplicação. */
    @Column(name = "check_in_radius_meters")
    private Integer checkInRadiusMeters;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Store() {
        // exigido pelo JPA
    }

    private Store(Instant createdAt) {
        this.active = true;
        this.createdAt = createdAt;
    }

    /** Cria uma loja ativa. Coordenadas em graus decimais (WGS 84). */
    public static Store create(String name, String address, String city, BrazilianState state, String region,
            double latitude, double longitude, Instant createdAt) {
        Store store = new Store(createdAt);
        store.updateDetails(name, address, city, state, region);
        store.relocate(latitude, longitude);
        return store;
    }

    public void updateDetails(String newName, String newAddress, String newCity, BrazilianState newState,
            String newRegion) {
        this.name = newName.trim();
        this.address = newAddress.trim();
        this.city = newCity.trim();
        this.state = newState;
        this.region = newRegion.trim();
    }

    /** Altera as duas coordenadas de uma vez, para a loja nunca ficar em um ponto misto. */
    public void relocate(double newLatitude, double newLongitude) {
        this.latitude = newLatitude;
        this.longitude = newLongitude;
    }

    /** @param newRadiusMeters nulo volta ao padrão da aplicação */
    public void changeCheckInRadius(Integer newRadiusMeters) {
        this.checkInRadiusMeters = newRadiusMeters;
    }

    /** Raio que vale no check-in: o próprio da loja ou, sem ele, o padrão da aplicação. */
    public int effectiveCheckInRadiusMeters(int defaultRadiusMeters) {
        return Objects.requireNonNullElse(checkInRadiusMeters, defaultRadiusMeters);
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public String getCity() {
        return city;
    }

    public BrazilianState getState() {
        return state;
    }

    public String getRegion() {
        return region;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public Integer getCheckInRadiusMeters() {
        return checkInRadiusMeters;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
