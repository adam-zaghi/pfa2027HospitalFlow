package fr.hospitalflow.activity;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class ReferenceCatalog {

    private final RestClient client;
    private final ObjectMapper mapper;
    private final Duration ttl;
    private Map<String, Integer> physicalBeds = Map.of();
    private Instant expiresAt = Instant.EPOCH;

    public ReferenceCatalog(
            @Value("${hospitalflow.activity.reference-url}") String baseUrl,
            @Value("${hospitalflow.activity.reference-cache-ttl}") Duration ttl,
            ObjectMapper mapper) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
        this.ttl = ttl;
        this.mapper = mapper;
    }

    public synchronized int physicalBeds(String serviceCode) {
        if (!Instant.now().isBefore(expiresAt)) {
            String response = client.get().uri("/internal/reference/snapshot").retrieve().body(String.class);
            JsonNode snapshot = mapper.readTree(response);
            Map<String, Integer> refreshed = new HashMap<>();
            for (JsonNode service : snapshot.path("services")) {
                if (service.path("active").asBoolean()) {
                    String code = service.path("code").asText();
                    // Le référentiel livré utilise CHI ; le contrat des événements utilise SUR.
                    refreshed.put("CHI".equals(code) ? "SUR" : code, service.path("physicalBeds").asInt());
                }
            }
            physicalBeds = Map.copyOf(refreshed);
            expiresAt = Instant.now().plus(ttl);
        }
        Integer capacity = physicalBeds.get(serviceCode);
        if (capacity == null) {
            throw new IllegalStateException("No active reference service for " + serviceCode);
        }
        return capacity;
    }
}
