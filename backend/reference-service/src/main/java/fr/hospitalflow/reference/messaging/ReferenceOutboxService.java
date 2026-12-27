package fr.hospitalflow.reference.messaging;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReferenceOutboxService {

    private final ReferenceOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public ReferenceOutboxService(ReferenceOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public ReferenceChangedEvent enqueue(
            String eventType,
            String serviceCode,
            String sourceCode,
            Long version,
            Object payload) {
        ReferenceChangedEvent event = new ReferenceChangedEvent(
                UUID.randomUUID(),
                eventType,
                serviceCode,
                sourceCode,
                version,
                Instant.now(),
                payload);
        try {
            outboxRepository.save(new ReferenceOutboxEntity(event, objectMapper.writeValueAsString(event)));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize reference change event", exception);
        }
        return event;
    }
}
