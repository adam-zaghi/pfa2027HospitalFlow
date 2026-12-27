package fr.hospitalflow.quality.dto;

import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record EventValidationResult(
        boolean accepted,
        JsonNode normalizedEvent,
        UUID eventId,
        UUID traceId,
        String serviceCode,
        List<ValidationError> errors) {

    public EventValidationResult {
        errors = List.copyOf(errors);
    }
}
