package fr.hospitalflow.activity;

import java.time.Instant;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ActivityProcessor {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ReferenceCatalog references;
    private final ApplicationEventPublisher events;
    private final Duration staleAfter;

    public ActivityProcessor(JdbcTemplate jdbc, ObjectMapper mapper, ReferenceCatalog references,
            ApplicationEventPublisher events, @Value("${hospitalflow.activity.stale-after}") Duration staleAfter) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.references = references;
        this.events = events;
        this.staleAfter = staleAfter;
    }

    @Transactional
    public String process(String key, String rawEvent) {
        JsonNode event = mapper.readTree(rawEvent);
        String code = event.path("serviceCode").asText();
        if (!code.equals(key)) {
            return "REJECTED_KEY";
        }
        String type = event.path("eventType").asText();
        if (!Set.of("INITIAL_STATE", "ADMISSION", "DISCHARGE", "HEARTBEAT").contains(type)) {
            return "UNSUPPORTED";
        }
        UUID eventId = UUID.fromString(event.path("eventId").asText());
        String source = event.path("sourceId").asText();
        Instant occurredAt = Instant.parse(event.path("occurredAt").asText());
        String canonicalEvent = mapper.writeValueAsString(event);
        String prior = jdbc.query("SELECT event_json FROM app.applied_movement WHERE event_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, eventId);
        if (prior != null) {
            return prior.equals(canonicalEvent) ? "DUPLICATE" : "REJECTED_EVENT_ID_CONFLICT";
        }

        State state = jdbc.query("SELECT source_id, physical_beds, opened_beds, occupied_beds, active_stay_ids, "
                        + "last_sequence, state_version, last_signal_at FROM app.service_state WHERE service_code = ? FOR UPDATE",
                rs -> rs.next() ? new State(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4),
                        rs.getString(5), rs.getLong(6), rs.getLong(7), rs.getTimestamp(8).toInstant()) : null, code);
        Instant now = Instant.now();
        Instant signalAt = occurredAt.isAfter(now) ? now : occurredAt;
        if ("HEARTBEAT".equals(type)) {
            if (state == null || !state.sourceId().equals(source)) {
                return "IGNORED_HEARTBEAT";
            }
            jdbc.update("UPDATE app.service_state SET last_signal_at = GREATEST(last_signal_at, ?) WHERE service_code = ?",
                    at(signalAt), code);
            return "HEARTBEAT";
        }

        long sequence = event.path("sequence").asLong();
        if (state == null) {
            if (!"INITIAL_STATE".equals(type) || sequence != 1) {
                return "DEFERRED_MISSING_INITIAL_STATE";
            }
            int physicalBeds = references.physicalBeds(code);
            int openedBeds = event.path("payload").path("openedBeds").asInt();
            List<String> stays = strings(event.path("payload").path("activeStayIds"));
            if (openedBeds > physicalBeds || stays.size() > openedBeds
                    || new HashSet<>(stays).size() != stays.size()) {
                return "REJECTED_CAPACITY";
            }
            jdbc.update("INSERT INTO app.service_state (service_code, source_id, physical_beds, opened_beds, "
                            + "occupied_beds, active_stay_ids, last_sequence, state_version, updated_at, last_signal_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, 1, 1, ?, ?)",
                    code, source, physicalBeds, openedBeds, stays.size(), mapper.writeValueAsString(stays), at(now), at(signalAt));
            record(eventId, code, source, sequence, type, null, occurredAt, now, 1, canonicalEvent);
            stateChanged(code, 1, physicalBeds, openedBeds, stays.size(), sequence, now, signalAt);
            return "APPLIED";
        }
        if (!state.sourceId().equals(source)) {
            return "REJECTED_SOURCE";
        }
        if (sequence <= state.lastSequence()) {
            return "REJECTED_OLD_SEQUENCE";
        }
        if (sequence != state.lastSequence() + 1) {
            return "DEFERRED_SEQUENCE_GAP";
        }
        if ("INITIAL_STATE".equals(type)) {
            return "REJECTED_REINITIALIZATION";
        }
        UUID stayId = UUID.fromString(event.path("payload").path("stayId").asText());
        List<String> stays = strings(mapper.readTree(state.activeStayIds()));
        if ("ADMISSION".equals(type)) {
            if (stays.contains(stayId.toString())) {
                return "REJECTED_STAY_EXISTS";
            }
            if (state.occupiedBeds() >= state.openedBeds()) {
                return "REJECTED_CAPACITY";
            }
            stays.add(stayId.toString());
        } else {
            if (!stays.remove(stayId.toString())) {
                return "REJECTED_UNKNOWN_STAY";
            }
        }
        long version = state.stateVersion() + 1;
        jdbc.update("UPDATE app.service_state SET occupied_beds = ?, active_stay_ids = ?, last_sequence = ?, "
                        + "state_version = ?, updated_at = ?, last_signal_at = GREATEST(last_signal_at, ?) "
                        + "WHERE service_code = ?",
                stays.size(), mapper.writeValueAsString(stays), sequence, version, at(now), at(signalAt), code);
        record(eventId, code, source, sequence, type, stayId, occurredAt, now, version, canonicalEvent);
        stateChanged(code, version, state.physicalBeds(), state.openedBeds(), stays.size(),
                sequence, now, signalAt.isAfter(state.lastSignalAt()) ? signalAt : state.lastSignalAt());
        return "APPLIED";
    }

    private void stateChanged(String code, long version, int physicalBeds, int openedBeds,
            int occupiedBeds, long sequence, Instant now, Instant signalAt) {
        events.publishEvent(ActivityStateChanged.applied(code, version, physicalBeds, openedBeds,
                occupiedBeds, sequence, now, signalAt, staleAfter.toSeconds()));
    }

    private void record(UUID eventId, String code, String source, long sequence, String type,
            UUID stayId, Instant occurredAt, Instant now, long version, String eventJson) {
        jdbc.update("INSERT INTO app.applied_movement (event_id, service_code, source_id, sequence, event_type, "
                        + "stay_id, occurred_at, applied_at, state_version, event_json) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                eventId, code, source, sequence, type, stayId, at(occurredAt), at(now), version, eventJson);
    }

    private OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private record State(String sourceId, int physicalBeds, int openedBeds, int occupiedBeds,
            String activeStayIds, long lastSequence, long stateVersion, Instant lastSignalAt) {
    }
}
