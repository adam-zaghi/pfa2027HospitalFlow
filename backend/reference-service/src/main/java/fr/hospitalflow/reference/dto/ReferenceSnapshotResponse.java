package fr.hospitalflow.reference.dto;

import java.time.Instant;
import java.util.List;

public record ReferenceSnapshotResponse(
        Instant generatedAt,
        List<HospitalServiceResponse> services,
        List<HospitalDataSourceResponse> sources) {
}
