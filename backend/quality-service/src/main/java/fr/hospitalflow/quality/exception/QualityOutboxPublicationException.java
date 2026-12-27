package fr.hospitalflow.quality.exception;

import java.util.UUID;

public class QualityOutboxPublicationException extends RuntimeException {

    private final UUID eventId;

    public QualityOutboxPublicationException(UUID eventId, Throwable cause) {
        super("Could not publish accepted quality event " + eventId, cause);
        this.eventId = eventId;
    }

    public UUID getEventId() {
        return eventId;
    }
}
