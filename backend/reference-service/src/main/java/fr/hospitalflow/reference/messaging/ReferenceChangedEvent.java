package fr.hospitalflow.reference.messaging;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReferenceChangedEvent(
        UUID eventId,
        String eventType,
        String serviceCode,
        String sourceCode,
        Long version,
        Instant occurredAt,
        Object payload) {
}
