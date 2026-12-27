package fr.hospitalflow.reference.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reference_outbox", schema = "app")
public class ReferenceOutboxEntity {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "sequence_id", nullable = false, insertable = false, updatable = false)
    private Long sequenceId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 80)
    private String eventType;

    @Column(name = "service_code", nullable = false, updatable = false, length = 20)
    private String serviceCode;

    @Column(name = "source_code", updatable = false, length = 80)
    private String sourceCode;

    @Column(name = "version", nullable = false, updatable = false)
    private Long version;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "event_json", nullable = false, updatable = false, columnDefinition = "text")
    private String eventJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected ReferenceOutboxEntity() {
    }

    public ReferenceOutboxEntity(ReferenceChangedEvent event, String eventJson) {
        this.eventId = event.eventId();
        this.eventType = event.eventType();
        this.serviceCode = event.serviceCode();
        this.sourceCode = event.sourceCode();
        this.version = event.version();
        this.occurredAt = event.occurredAt();
        this.eventJson = eventJson;
        this.createdAt = event.occurredAt();
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getServiceCode() {
        return serviceCode;
    }

    public String getEventJson() {
        return eventJson;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }
}
