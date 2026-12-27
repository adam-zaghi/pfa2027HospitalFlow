package fr.hospitalflow.quality.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quality_processing", schema = "app")
public class QualityProcessingEntity {

    @Id
    @Column(name = "processing_id", nullable = false, updatable = false)
    private UUID processingId;

    @Column(name = "event_id", updatable = false)
    private UUID eventId;

    @Column(name = "trace_id", updatable = false)
    private UUID traceId;

    @Column(name = "service_code", columnDefinition = "text", updatable = false)
    private String serviceCode;

    @Column(name = "raw_event", columnDefinition = "text", updatable = false)
    private String rawEvent;

    @Column(name = "validated_event", columnDefinition = "text", updatable = false)
    private String validatedEvent;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16, updatable = false)
    private QualityProcessingStatus status;

    @Column(name = "validation_errors", nullable = false, columnDefinition = "text", updatable = false)
    private String validationErrors;

    @Column(name = "rejection_reason", columnDefinition = "text", updatable = false)
    private String rejectionReason;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    @Column(name = "source_topic", nullable = false, length = 249, updatable = false)
    private String sourceTopic;

    @Column(name = "source_partition", nullable = false, updatable = false)
    private Integer sourcePartition;

    @Column(name = "source_offset", nullable = false, updatable = false)
    private Long sourceOffset;

    @Column(name = "source_key", columnDefinition = "text", updatable = false)
    private String sourceKey;

    @Column(name = "kafka_timestamp", updatable = false)
    private Instant kafkaTimestamp;

    @Column(name = "deduplicated", nullable = false, updatable = false)
    private boolean deduplicated;

    protected QualityProcessingEntity() {
    }

    public QualityProcessingEntity(
            UUID processingId,
            UUID eventId,
            UUID traceId,
            String serviceCode,
            String rawEvent,
            String validatedEvent,
            QualityProcessingStatus status,
            String validationErrors,
            String rejectionReason,
            Instant processedAt,
            String sourceTopic,
            Integer sourcePartition,
            Long sourceOffset,
            String sourceKey,
            Instant kafkaTimestamp,
            boolean deduplicated) {
        this.processingId = processingId;
        this.eventId = eventId;
        this.traceId = traceId;
        this.serviceCode = serviceCode;
        this.rawEvent = rawEvent;
        this.validatedEvent = validatedEvent;
        this.status = status;
        this.validationErrors = validationErrors;
        this.rejectionReason = rejectionReason;
        this.processedAt = processedAt;
        this.sourceTopic = sourceTopic;
        this.sourcePartition = sourcePartition;
        this.sourceOffset = sourceOffset;
        this.sourceKey = sourceKey;
        this.kafkaTimestamp = kafkaTimestamp;
        this.deduplicated = deduplicated;
    }

    public QualityProcessingStatus getStatus() {
        return status;
    }

    public UUID getEventId() {
        return eventId;
    }

    public boolean isDeduplicated() {
        return deduplicated;
    }
}
