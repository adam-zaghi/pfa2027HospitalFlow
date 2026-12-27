package fr.hospitalflow.reference.messaging;

public record HospitalServiceChangedPayload(
        String name,
        Integer physicalBeds,
        Boolean active) {
}
