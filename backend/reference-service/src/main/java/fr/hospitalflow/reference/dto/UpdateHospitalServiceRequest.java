package fr.hospitalflow.reference.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateHospitalServiceRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @PositiveOrZero Long version) {
}
