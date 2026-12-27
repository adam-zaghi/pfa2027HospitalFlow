package fr.hospitalflow.quality.messaging;

import fr.hospitalflow.quality.exception.QualityOutboxPublicationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "hospitalflow.quality.outbox.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class QualityOutboxScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(QualityOutboxScheduler.class);

    private final QualityOutboxDeliveryService deliveryService;

    public QualityOutboxScheduler(QualityOutboxDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Scheduled(fixedDelayString = "${hospitalflow.quality.outbox.poll-interval:1s}")
    public void publishPendingEvents() {
        try {
            deliveryService.deliverPendingEvents();
        } catch (QualityOutboxPublicationException exception) {
            LOGGER.error(
                    "Accepted event {} remains in the quality outbox and will be retried",
                    exception.getEventId(),
                    exception);
        }
    }
}
