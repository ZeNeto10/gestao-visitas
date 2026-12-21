package br.com.zeneto.api.visit.domain;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Visita de um promotor a uma loja. Raiz do agregado que inclui o checklist. */
@Entity
@Table(name = "visits")
public class Visit {

    static final String DATE_IN_THE_PAST = "A visita não pode ser agendada para uma data passada.";
    static final String DATE_TOO_FAR = "A visita só pode ser agendada com até 1 ano de antecedência.";
    static final String STORE_INACTIVE = "A loja está inativa e não pode receber visitas.";
    static final String INVALID_PROMOTER =
            "A visita só pode ser agendada para um usuário ativo com perfil de promotor.";

    static final String CANNOT_CANCEL = "Só é possível cancelar uma visita agendada e ainda não iniciada.";
    static final String CANNOT_MISS =
            "Só é possível marcar como não realizada uma visita agendada e ainda não iniciada.";
    static final String MISSED_TOO_EARLY =
            "A visita só pode ser marcada como não realizada a partir da data agendada.";

    static final String CANNOT_CHECK_IN = "Só é possível fazer check-in em uma visita agendada e ainda não iniciada.";
    static final String CHECK_IN_ON_ANOTHER_DATE = "O check-in só é permitido na data agendada.";
    static final String OUTSIDE_RADIUS =
            "Você está a %d m da loja. O check-in só é permitido a até %d m de distância.";

    static final String CANNOT_CHECK_OUT = "Só é possível fazer check-out de uma visita em andamento.";
    static final String CANNOT_CLOSE = "Só é possível encerrar uma visita em andamento.";
    static final String CHECKLIST_LOCKED = "Só é possível alterar o checklist de uma visita em andamento.";
    static final String ITEM_NOT_FOUND = "Item do checklist não encontrado.";

    private static final int MAX_YEARS_IN_ADVANCE = 1;

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "promoter_id", nullable = false, updatable = false)
    private User promoter;

    /** Quem agendou. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supervisor_id", nullable = false, updatable = false)
    private User supervisor;

    /** Data local no fuso da operação. */
    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VisitStatus status;

    @Column(name = "check_in_at")
    private Instant checkInAt;

    @Column(name = "check_in_latitude")
    private Double checkInLatitude;

    @Column(name = "check_in_longitude")
    private Double checkInLongitude;

    @Column(name = "check_in_accuracy_meters")
    private Double checkInAccuracyMeters;

    /** Distância até a loja calculada no check-in; nula nas visitas iniciadas antes da versão 1.3.0. */
    @Column(name = "check_in_distance_meters")
    private Double checkInDistanceMeters;

    /** Raio que valia no check-in, próprio da loja ou o padrão; nulo nas visitas iniciadas antes da versão 1.3.0. */
    @Column(name = "check_in_radius_meters")
    private Integer checkInRadiusMeters;

    @Column(name = "check_out_at")
    private Instant checkOutAt;

    @Column(name = "check_out_latitude")
    private Double checkOutLatitude;

    @Column(name = "check_out_longitude")
    private Double checkOutLongitude;

    @Column(name = "check_out_accuracy_meters")
    private Double checkOutAccuracyMeters;

    /** Preenchido, com {@code closedBy}, só quando o supervisor encerra a visita no lugar do check-out. */
    @Column(name = "closed_at")
    private Instant closedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closed_by_id")
    private User closedBy;

    /** Horário do cancelamento ou da não realização; nulo também nas visitas anteriores a esse registro. */
    @Column(name = "dismissed_at")
    private Instant dismissedAt;

    /** Só o id de quem cancelou ou marcou como não realizada; nulo no cancelamento automático. */
    @Column(name = "dismissed_by_id")
    private UUID dismissedById;

    /** Nulo enquanto a visita não for concluída. O banco calcula {@code completed_with_pending_items} a partir dele. */
    @Column(name = "pending_items_count")
    private Integer pendingItemsCount;

    /** Motivo do cancelamento, da não realização ou do encerramento pelo supervisor. */
    @Column(name = "status_reason", length = 200)
    private String statusReason;

    @Column(length = 1000)
    private String notes;

    @OneToMany(mappedBy = "visit", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<ChecklistItem> checklist = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Visit() {
        // exigido pelo JPA
    }

    private Visit(Store store, User promoter, User supervisor, LocalDate scheduledDate, String notes,
            Instant createdAt) {
        this.store = store;
        this.promoter = promoter;
        this.supervisor = supervisor;
        this.scheduledDate = scheduledDate;
        this.status = VisitStatus.SCHEDULED;
        this.notes = notes;
        this.createdAt = createdAt;
    }

    /**
     * Agenda uma visita.
     *
     * @param today data atual no fuso da operação
     * @throws BusinessRuleException se a data já passou ou está a mais de 1 ano, a loja estiver inativa ou o usuário não for promotor ativo
     */
    public static Visit schedule(Store store, User promoter, User supervisor, LocalDate scheduledDate, String notes,
            List<String> checklist, LocalDate today, Instant createdAt) {
        if (scheduledDate.isBefore(today)) {
            throw new BusinessRuleException("scheduledDate", DATE_IN_THE_PAST);
        }
        if (scheduledDate.isAfter(today.plusYears(MAX_YEARS_IN_ADVANCE))) {
            throw new BusinessRuleException("scheduledDate", DATE_TOO_FAR);
        }
        if (!store.isActive()) {
            throw new BusinessRuleException("storeId", STORE_INACTIVE);
        }
        if (!promoter.isActive() || promoter.getRole() != Role.PROMOTER) {
            throw new BusinessRuleException("promoterId", INVALID_PROMOTER);
        }
        Visit visit = new Visit(store, promoter, supervisor, scheduledDate, notes, createdAt);
        for (String description : checklist) {
            visit.checklist.add(new ChecklistItem(visit, visit.checklist.size(), description));
        }
        return visit;
    }

    /**
     * Inicia a visita.
     *
     * @param defaultRadiusMeters raio usado quando a loja não tem um próprio
     * @param today data atual no fuso da operação
     * @throws BusinessRuleException se a visita já tiver sido iniciada ou encerrada, se não for a data agendada ou se
     *     o promotor estiver fora do raio da loja
     */
    public void checkIn(CheckInLocation location, int defaultRadiusMeters, LocalDate today, Instant now) {
        requireTransitionTo(VisitStatus.IN_PROGRESS, CANNOT_CHECK_IN);
        if (!scheduledDate.equals(today)) {
            throw new BusinessRuleException(CHECK_IN_ON_ANOTHER_DATE);
        }
        int radius = store.effectiveCheckInRadiusMeters(defaultRadiusMeters);
        double distance = location.distanceInMetersTo(store.getLatitude(), store.getLongitude());
        if (distance > radius) {
            // Arredonda para cima: 100,2 m com raio de 100 m não pode aparecer como "100 m"
            throw new BusinessRuleException(OUTSIDE_RADIUS.formatted((long) Math.ceil(distance), radius));
        }
        this.status = VisitStatus.IN_PROGRESS;
        this.checkInAt = now;
        this.checkInLatitude = location.latitude();
        this.checkInLongitude = location.longitude();
        this.checkInAccuracyMeters = location.accuracyMeters();
        this.checkInDistanceMeters = distance;
        this.checkInRadiusMeters = radius;
    }

    /**
     * Marca ou desmarca um item do checklist.
     *
     * @return se o item mudou; quem chama deve então incrementar a versão da visita, que o JPA não altera por causa
     *     de um item
     * @throws BusinessRuleException se a visita não estiver em andamento
     * @throws ResourceNotFoundException se o item não for desta visita
     */
    public boolean markItem(UUID itemId, boolean done) {
        if (status != VisitStatus.IN_PROGRESS) {
            throw new BusinessRuleException(CHECKLIST_LOCKED);
        }
        ChecklistItem item = checklist.stream()
                .filter(candidate -> candidate.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ITEM_NOT_FOUND));
        boolean changed = item.isDone() != done;
        item.mark(done);
        return changed;
    }

    /**
     * Encerra a visita, em qualquer data: ela pode ter atravessado a meia-noite. Itens pendentes não impedem o
     * check-out, mas ficam registrados.
     *
     * @throws BusinessRuleException se a visita não estiver em andamento
     */
    public void checkOut(CheckOutLocation location, Instant now) {
        complete(CANNOT_CHECK_OUT);
        this.checkOutAt = now;
        this.checkOutLatitude = location.latitude();
        this.checkOutLongitude = location.longitude();
        this.checkOutAccuracyMeters = location.accuracyMeters();
    }

    /**
     * Encerra uma visita cujo check-out não foi feito. O check-out continua vazio, porque não se sabe quando o
     * promotor saiu da loja.
     *
     * @param reason opcional
     * @throws BusinessRuleException se a visita não estiver em andamento
     */
    public void closeBySupervisor(User closingSupervisor, String reason, Instant now) {
        complete(CANNOT_CLOSE);
        this.closedAt = now;
        this.closedBy = closingSupervisor;
        this.statusReason = trimOrNull(reason);
    }

    private void complete(String invalidTransitionMessage) {
        requireTransitionTo(VisitStatus.COMPLETED, invalidTransitionMessage);
        this.status = VisitStatus.COMPLETED;
        this.pendingItemsCount = (int) checklist.stream().filter(item -> !item.isDone()).count();
    }

    private static String trimOrNull(String text) {
        return text == null ? null : text.trim();
    }

    /** @throws BusinessRuleException se a visita já tiver sido iniciada ou encerrada */
    public void cancel(String reason, UUID canceledById, Instant now) {
        requireTransitionTo(VisitStatus.CANCELED, CANNOT_CANCEL);
        dismiss(VisitStatus.CANCELED, reason, canceledById, now);
    }

    /**
     * Cancela a visita por causa de outra ação, como a desativação da loja. Fica sem autor.
     *
     * @throws BusinessRuleException se a visita já tiver sido iniciada ou encerrada
     */
    public void cancelAutomatically(String reason, Instant now) {
        cancel(reason, null, now);
    }

    /**
     * Marca a visita como não realizada.
     *
     * @param reason opcional
     * @param today data atual no fuso da operação
     * @throws BusinessRuleException se a visita já tiver sido iniciada ou encerrada, ou se a data ainda não chegou
     */
    public void miss(String reason, UUID missedById, LocalDate today, Instant now) {
        requireTransitionTo(VisitStatus.MISSED, CANNOT_MISS);
        if (scheduledDate.isAfter(today)) {
            throw new BusinessRuleException(MISSED_TOO_EARLY);
        }
        dismiss(VisitStatus.MISSED, reason, missedById, now);
    }

    private void dismiss(VisitStatus target, String reason, UUID dismissedBy, Instant now) {
        this.status = target;
        this.statusReason = trimOrNull(reason);
        this.dismissedAt = now;
        this.dismissedById = dismissedBy;
    }

    private void requireTransitionTo(VisitStatus target, String invalidTransitionMessage) {
        if (!status.canChangeTo(target)) {
            throw new BusinessRuleException(invalidTransitionMessage);
        }
    }

    /**
     * Ações que quem consulta pode executar agora, na ordem de {@link VisitAction}. Seguem as mesmas regras das
     * ações; não consideram o que depende de outros dados ou do momento da ação: a distância até a loja, outra
     * visita em andamento ou um usuário desativado depois do login.
     *
     * @param today data atual no fuso da operação
     */
    public List<VisitAction> allowedActionsFor(Viewer viewer, LocalDate today) {
        return Arrays.stream(VisitAction.values())
                .filter(action -> action.performedBy() == viewer.role())
                .filter(action -> action.performedBy() != Role.PROMOTER || belongsTo(viewer.id()))
                .filter(action -> allows(action, today))
                .toList();
    }

    private boolean allows(VisitAction action, LocalDate today) {
        return switch (action) {
            case CHECK_IN -> status.canChangeTo(VisitStatus.IN_PROGRESS) && scheduledDate.equals(today);
            case UPDATE_CHECKLIST -> status == VisitStatus.IN_PROGRESS;
            case CHECK_OUT, CLOSE -> status.canChangeTo(VisitStatus.COMPLETED);
            case CANCEL -> status.canChangeTo(VisitStatus.CANCELED);
            case MISS -> status.canChangeTo(VisitStatus.MISSED) && !scheduledDate.isAfter(today);
        };
    }

    public boolean belongsTo(UUID promoterId) {
        return promoter.getId().equals(promoterId);
    }

    public UUID getId() {
        return id;
    }

    public Store getStore() {
        return store;
    }

    public User getPromoter() {
        return promoter;
    }

    public User getSupervisor() {
        return supervisor;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public VisitStatus getStatus() {
        return status;
    }

    public Instant getCheckInAt() {
        return checkInAt;
    }

    public Double getCheckInLatitude() {
        return checkInLatitude;
    }

    public Double getCheckInLongitude() {
        return checkInLongitude;
    }

    public Double getCheckInAccuracyMeters() {
        return checkInAccuracyMeters;
    }

    public Double getCheckInDistanceMeters() {
        return checkInDistanceMeters;
    }

    public Integer getCheckInRadiusMeters() {
        return checkInRadiusMeters;
    }

    public Instant getCheckOutAt() {
        return checkOutAt;
    }

    public Double getCheckOutLatitude() {
        return checkOutLatitude;
    }

    public Double getCheckOutLongitude() {
        return checkOutLongitude;
    }

    public Double getCheckOutAccuracyMeters() {
        return checkOutAccuracyMeters;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public User getClosedBy() {
        return closedBy;
    }

    public boolean isClosedBySupervisor() {
        return closedAt != null;
    }

    public Instant getDismissedAt() {
        return dismissedAt;
    }

    public UUID getDismissedById() {
        return dismissedById;
    }

    public Integer getPendingItemsCount() {
        return pendingItemsCount;
    }

    /** @return nulo enquanto a visita não for concluída */
    public Boolean isCompletedWithPendingItems() {
        return pendingItemsCount == null ? null : pendingItemsCount > 0;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public String getNotes() {
        return notes;
    }

    public List<ChecklistItem> getChecklist() {
        return Collections.unmodifiableList(checklist);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
