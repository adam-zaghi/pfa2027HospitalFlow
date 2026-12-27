package fr.hospitalflow.activity;

import java.time.Instant;

public record ActivityStateChanged(
        String serviceCode,
        long stateVersion,
        int physicalBeds,
        int openedBeds,
        int occupiedBeds,
        int availableBeds,
        double occupancyRate,
        long lastSequence,
        Instant updatedAt,
        String freshness) {

    public static ActivityStateChanged applied(String serviceCode, long stateVersion,
            int physicalBeds, int openedBeds, int occupiedBeds, long lastSequence,
            Instant updatedAt, Instant lastSignalAt, long staleAfterSeconds) {
        return new ActivityStateChanged(
                serviceCode, stateVersion, physicalBeds, openedBeds, occupiedBeds,
                openedBeds - occupiedBeds,
                openedBeds == 0 ? 0 : occupiedBeds * 100.0 / openedBeds,
                lastSequence, updatedAt,
                lastSignalAt.plusSeconds(staleAfterSeconds).isBefore(updatedAt) ? "STALE" : "CURRENT");
    }
}
