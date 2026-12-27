package fr.hospitalflow.quality.messaging;

import fr.hospitalflow.quality.entity.QualityOutboxEntity;
import fr.hospitalflow.quality.exception.QualityOutboxPublicationException;
import fr.hospitalflow.quality.repository.QualityOutboxRepository;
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
public class QualityOutboxDeliveryService {

    private final QualityOutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final int batchSize;
    private final Duration sendTimeout;

    public QualityOutboxDeliveryService(
            QualityOutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${hospitalflow.quality.validated-topic}") String topic,
            @Value("${hospitalflow.quality.outbox.batch-size:50}") int batchSize,
            @Value("${hospitalflow.quality.outbox.send-timeout:5s}") Duration sendTimeout) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.batchSize = batchSize;
        this.sendTimeout = sendTimeout;
    }

    @Transactional
    public int deliverPendingEvents() {
        List<QualityOutboxEntity> pendingEvents = outboxRepository.lockPending(batchSize);
        for (QualityOutboxEntity event : pendingEvents) {
            try {
                kafkaTemplate.send(topic, event.getServiceCode(), event.getEventJson())
                        .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
                event.markPublished(Instant.now());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new QualityOutboxPublicationException(event.getEventId(), exception);
            } catch (ExecutionException | TimeoutException exception) {
                throw new QualityOutboxPublicationException(event.getEventId(), exception);
            }
        }
        return pendingEvents.size();
    }
}
