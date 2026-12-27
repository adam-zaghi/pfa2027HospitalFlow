package fr.hospitalflow.quality.dto;

import java.util.UUID;

public record ProcessingOutcome(String status, UUID eventId, boolean deduplicated, String rejectionReason) {
}
