package fr.hospitalflow.quality.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quality_outbox", schema = "app")
public class QualityOutboxEntity {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "service_code", nullable = false, length = 3, updatable = false)
    private String serviceCode;

    @Column(name = "event_json", nullable = false, columnDefinition = "text", updatable = false)
    private String eventJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected QualityOutboxEntity() {
    }

    public QualityOutboxEntity(UUID eventId, String serviceCode, String eventJson, Instant createdAt) {
        this.eventId = eventId;
        this.serviceCode = serviceCode;
        this.eventJson = eventJson;
        this.createdAt = createdAt;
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

    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }
}
