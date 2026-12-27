package fr.hospitalflow.reference.exception;

import java.util.UUID;

public class OutboxPublicationException extends RuntimeException {

    private final UUID eventId;

    public OutboxPublicationException(UUID eventId, Throwable cause) {
        super("Could not publish reference event " + eventId, cause);
        this.eventId = eventId;
    }

    public UUID getEventId() {
        return eventId;
    }
}
