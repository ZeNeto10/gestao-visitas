package br.com.zeneto.api.store.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Loja visitada pelos promotores. Nunca é excluída fisicamente, apenas desativada. */
@Entity
@Table(name = "stores")
public class Store {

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

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Store() {
        // exigido pelo JPA
    }

    private Store(String name, String address, String city, BrazilianState state, String region,
            double latitude, double longitude, Instant createdAt) {
        this.name = name.trim();
        this.address = address.trim();
        this.city = city.trim();
        this.state = state;
        this.region = region.trim();
        this.latitude = latitude;
        this.longitude = longitude;
        this.active = true;
        this.createdAt = createdAt;
    }

    /** Cria uma loja ativa. Coordenadas em graus decimais (WGS 84). */
    public static Store create(String name, String address, String city, BrazilianState state, String region,
            double latitude, double longitude, Instant createdAt) {
        return new Store(name, address, city, state, region, latitude, longitude, createdAt);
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

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
