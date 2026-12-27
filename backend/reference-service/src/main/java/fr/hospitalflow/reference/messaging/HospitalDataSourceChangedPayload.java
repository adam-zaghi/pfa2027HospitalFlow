package fr.hospitalflow.reference.messaging;

import java.util.UUID;

public record HospitalDataSourceChangedPayload(
        UUID id,
        String sourceCode,
        String hospitalServiceCode,
        Boolean active) {
}
