package fr.hospitalflow.reference.messaging;

import fr.hospitalflow.reference.exception.OutboxPublicationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "hospitalflow.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class ReferenceOutboxScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReferenceOutboxScheduler.class);

    private final ReferenceOutboxDeliveryService deliveryService;

    public ReferenceOutboxScheduler(ReferenceOutboxDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Scheduled(fixedDelayString = "${hospitalflow.outbox.poll-interval:1s}")
    public void publishPendingEvents() {
        try {
            deliveryService.deliverPendingEvents();
        } catch (OutboxPublicationException exception) {
            LOGGER.error(
                    "Reference event {} remains in the outbox and will be retried",
                    exception.getEventId(),
                    exception);
        }
    }
}
