package fr.hospitalflow.quality;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
public class QualityEventsController {

    private static final String COLUMNS = "SELECT event_id, trace_id, service_code, raw_event, "
            + "status, validation_errors, processed_at FROM app.quality_processing";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public QualityEventsController(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @GetMapping("/api/events")
    public ReceivedEventPage list(
            @RequestParam(required = false) String serviceCode,
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) UUID eventId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 200 || (from != null && to != null && !from.isBefore(to))
                || (status != null && !List.of("ACCEPTED", "REJECTED").contains(status))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid event search parameters");
        }

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> values = new ArrayList<>();
        if (serviceCode != null && !serviceCode.isBlank()) {
            where.append(" AND service_code = ?");
            values.add(serviceCode);
        }
        if (eventId != null) {
            where.append(" AND event_id = ?");
            values.add(eventId);
        }
        if (status != null) {
            where.append(" AND status = ?");
            values.add(status);
        }
        if (from != null) {
            where.append(" AND processed_at >= ?");
            values.add(Timestamp.from(from));
        }
        if (to != null) {
            where.append(" AND processed_at < ?");
            values.add(Timestamp.from(to));
        }

        if (sourceId != null && !sourceId.isBlank()) {
            List<ReceivedEvent> matching = jdbc.query(COLUMNS + where + " ORDER BY processed_at DESC, event_id DESC",
                    this::event, values.toArray()).stream().filter(row -> sourceId.equals(row.sourceId())).toList();
            return new ReceivedEventPage(matching.stream().skip((long) page * size).limit(size).toList(),
                    page, size, matching.size());
        }

        long total = jdbc.queryForObject("SELECT count(*) FROM app.quality_processing" + where,
                Long.class, values.toArray());
        values.add(size);
        values.add((long) page * size);
        List<ReceivedEvent> items = jdbc.query(COLUMNS + where + " ORDER BY processed_at DESC, event_id DESC "
                + "LIMIT ? OFFSET ?", this::event, values.toArray());
        return new ReceivedEventPage(items, page, size, total);
    }

    private ReceivedEvent event(ResultSet rs, int row) throws SQLException {
        String raw = rs.getString("raw_event");
        JsonNode parsed = parse(raw);
        JsonNode errors = parse(rs.getString("validation_errors"));
        List<String> errorCodes = new ArrayList<>();
        if (errors != null && errors.isArray()) {
            errors.forEach(error -> errorCodes.add(error.path("code").asText()));
        }
        return new ReceivedEvent((UUID) rs.getObject("event_id"), (UUID) rs.getObject("trace_id"),
                text(parsed, "sourceId"), rs.getString("service_code"),
                parsed != null && parsed.path("sequence").isIntegralNumber()
                        ? parsed.path("sequence").asLong() : null,
                text(parsed, "eventType"), occurredAt(text(parsed, "occurredAt")),
                rs.getTimestamp("processed_at").toInstant(), rs.getString("status"), raw,
                parsed == null ? null : parsed.get("payload"), errorCodes);
    }

    private JsonNode parse(String json) {
        try {
            return mapper.readTree(json);
        } catch (JacksonException exception) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        return node != null && node.path(field).isTextual() ? node.path(field).asText() : null;
    }

    private Instant occurredAt(String timestamp) {
        try {
            return timestamp == null ? null : OffsetDateTime.parse(timestamp).toInstant();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    public record ReceivedEvent(UUID eventId, UUID traceId, String sourceId, String serviceCode,
            Long sequence, String eventType, Instant occurredAt, Instant receivedAt,
            String validationStatus, String rawMessage, JsonNode payload, List<String> validationErrors) {
    }

    public record ReceivedEventPage(List<ReceivedEvent> items, int page, int size, long totalItems) {
    }
}
