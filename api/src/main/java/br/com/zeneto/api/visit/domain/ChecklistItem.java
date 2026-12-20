package br.com.zeneto.api.visit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Item do checklist; faz parte do agregado {@link Visit} e só é criado e alterado por meio dele. */
@Entity
@Table(name = "checklist_items")
public class ChecklistItem {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "visit_id", nullable = false, updatable = false)
    private Visit visit;

    @Column(nullable = false, updatable = false)
    private int position;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false)
    private boolean done;

    protected ChecklistItem() {
        // exigido pelo JPA
    }

    ChecklistItem(Visit visit, int position, String description) {
        this.visit = visit;
        this.position = position;
        this.description = description.trim();
    }

    void mark(boolean newDone) {
        this.done = newDone;
    }

    public UUID getId() {
        return id;
    }

    public String getDescription() {
        return description;
    }

    public boolean isDone() {
        return done;
    }
}
