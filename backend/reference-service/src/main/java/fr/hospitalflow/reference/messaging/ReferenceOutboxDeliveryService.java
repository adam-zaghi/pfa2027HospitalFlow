package fr.hospitalflow.reference.messaging;

import fr.hospitalflow.reference.exception.OutboxPublicationException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReferenceOutboxDeliveryService {

    private final ReferenceOutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final int batchSize;
    private final Duration sendTimeout;

    public ReferenceOutboxDeliveryService(
            ReferenceOutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${hospitalflow.reference-events.topic}") String topic,
            @Value("${hospitalflow.outbox.batch-size:50}") int batchSize,
            @Value("${hospitalflow.outbox.send-timeout:30s}") Duration sendTimeout) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.batchSize = batchSize;
        this.sendTimeout = sendTimeout;
    }

    @Transactional
    public int deliverPendingEvents() {
        List<ReferenceOutboxEntity> pendingEvents = outboxRepository.lockPending(batchSize);
        for (ReferenceOutboxEntity event : pendingEvents) {
            try {
                kafkaTemplate.send(topic, event.getServiceCode(), event.getEventJson())
                        .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
                event.markPublished(Instant.now());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new OutboxPublicationException(event.getEventId(), exception);
            } catch (ExecutionException | TimeoutException exception) {
                throw new OutboxPublicationException(event.getEventId(), exception);
            }
        }
        return pendingEvents.size();
    }
}
