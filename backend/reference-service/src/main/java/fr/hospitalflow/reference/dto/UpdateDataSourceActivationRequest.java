package fr.hospitalflow.reference.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateDataSourceActivationRequest(
        @NotNull Boolean active,
        @NotNull @PositiveOrZero Long version) {
}
