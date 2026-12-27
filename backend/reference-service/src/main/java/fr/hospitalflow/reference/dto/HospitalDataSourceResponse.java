package fr.hospitalflow.reference.dto;

import java.time.Instant;
import java.util.UUID;

public record HospitalDataSourceResponse(
        UUID id,
        String sourceCode,
        String hospitalServiceCode,
        Boolean active,
        Long hospitalServiceVersion,
        Instant createdAt,
        Instant updatedAt) {
}
