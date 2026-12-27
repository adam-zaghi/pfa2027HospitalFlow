package fr.hospitalflow.reference.dto;

import java.time.Instant;

public record HospitalServiceResponse(
        String code,
        String name,
        Integer physicalBeds,
        Boolean active,
        Long version,
        Instant createdAt,
        Instant updatedAt) {
}
