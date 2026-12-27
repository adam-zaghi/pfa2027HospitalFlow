package fr.hospitalflow.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ActivityWebSocketPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActivityWebSocketPublisher.class);
    private final SimpMessagingTemplate messaging;

    public ActivityWebSocketPublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(ActivityStateChanged state) {
        try {
            messaging.convertAndSend("/topic/activity", state);
        } catch (RuntimeException exception) {
            LOGGER.error("Could not publish activity notification serviceCode={} stateVersion={}",
                    state.serviceCode(), state.stateVersion(), exception);
        }
    }
}
