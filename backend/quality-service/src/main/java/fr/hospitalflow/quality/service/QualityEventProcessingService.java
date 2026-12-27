package fr.hospitalflow.quality.service;

import fr.hospitalflow.quality.dto.EventValidationResult;
import fr.hospitalflow.quality.dto.ProcessingOutcome;
import fr.hospitalflow.quality.dto.ValidationError;
import fr.hospitalflow.quality.entity.QualityOutboxEntity;
import fr.hospitalflow.quality.entity.QualityProcessingEntity;
import fr.hospitalflow.quality.entity.QualityProcessingStatus;
import fr.hospitalflow.quality.repository.QualityOutboxRepository;
import fr.hospitalflow.quality.repository.QualityProcessingRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class QualityEventProcessingService {

    private final BusinessEventValidator validator;
    private final QualityProcessingRepository processingRepository;
    private final QualityOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public QualityEventProcessingService(
            BusinessEventValidator validator,
            QualityProcessingRepository processingRepository,
            QualityOutboxRepository outboxRepository,
            ObjectMapper objectMapper) {
        this.validator = validator;
        this.processingRepository = processingRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProcessingOutcome process(ConsumerRecord<String, String> record) {
        if (processingRepository.existsBySourceTopicAndSourcePartitionAndSourceOffset(
                record.topic(), record.partition(), record.offset())) {
            return new ProcessingOutcome("ALREADY_PROCESSED", null, true, null);
        }

        Instant processedAt = Instant.now();
        EventValidationResult validation = validator.validate(record.value());
        QualityProcessingStatus status = validation.accepted()
                ? QualityProcessingStatus.ACCEPTED
                : QualityProcessingStatus.REJECTED;
        String validatedJson = null;
        String rejectionReason = validation.accepted() ? null : rejectionReason(validation.errors());
        boolean deduplicated = false;
        List<ValidationError> errors = validation.errors();

        if (validation.accepted()) {
            validatedJson = serialize(validation.normalizedEvent());
            int inserted = outboxRepository.enqueueIfAbsent(
                    validation.eventId(),
                    validation.serviceCode(),
                    validatedJson,
                    processedAt);
            if (inserted == 0) {
                QualityOutboxEntity existing = outboxRepository.findById(validation.eventId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Quality outbox conflict did not resolve to an existing event."));
                if (sameEvent(existing.getEventJson(), validation.normalizedEvent())) {
                    deduplicated = true;
                } else {
                    status = QualityProcessingStatus.REJECTED;
                    validatedJson = null;
                    errors = List.of(new ValidationError(
                            "EVENT_ID_CONTENT_CONFLICT",
                            "eventId has already been used with different event content."));
                    rejectionReason = rejectionReason(errors);
                }
            }
        }

        QualityProcessingEntity processing = new QualityProcessingEntity(
                UUID.randomUUID(),
                validation.eventId(),
                validation.traceId(),
                validation.serviceCode(),
                record.value(),
                validatedJson,
                status,
                serialize(errors),
                rejectionReason,
                processedAt,
                record.topic(),
                record.partition(),
                record.offset(),
                record.key(),
                record.timestamp() < 0 ? null : Instant.ofEpochMilli(record.timestamp()),
                deduplicated);
        processingRepository.save(processing);
        return new ProcessingOutcome(status.name(), validation.eventId(), deduplicated, rejectionReason);
    }

    private String rejectionReason(List<ValidationError> errors) {
        return errors.stream()
                .map(ValidationError::code)
                .distinct()
                .collect(Collectors.joining(","));
    }

    private boolean sameEvent(String existingJson, JsonNode validatedEvent) {
        try {
            JsonNode existingEvent = objectMapper.readTree(existingJson);
            return existingEvent.equals(validatedEvent);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored quality outbox event is not valid JSON.", exception);
        }
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize quality processing data.", exception);
        }
    }
}
