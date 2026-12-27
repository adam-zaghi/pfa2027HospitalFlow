package fr.hospitalflow.activity;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ActivityController {

    private final JdbcTemplate jdbc;
    private final Duration staleAfter;

    public ActivityController(JdbcTemplate jdbc, @Value("${hospitalflow.activity.stale-after}") Duration staleAfter) {
        this.jdbc = jdbc;
        this.staleAfter = staleAfter;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to) {
        Period period = period(from, to);
        Instant now = Instant.now();
        List<ServiceState> services = jdbc.query("SELECT service_code, physical_beds, opened_beds, occupied_beds, "
                        + "last_sequence, state_version, updated_at, last_signal_at FROM app.service_state ORDER BY service_code",
                (rs, row) -> state(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4),
                        rs.getLong(5), rs.getLong(6), rs.getTimestamp(7).toInstant(),
                        rs.getTimestamp(8).toInstant(), now));
        long admissions = count(null, "ADMISSION", period);
        long discharges = count(null, "DISCHARGE", period);
        return new Dashboard(now, services, period.from(), period.to(), admissions, discharges);
    }

    @GetMapping("/dashboard/services/{code}/state")
    public ServiceState serviceState(@PathVariable String code) {
        List<ServiceState> rows = jdbc.query("SELECT service_code, physical_beds, opened_beds, occupied_beds, "
                        + "last_sequence, state_version, updated_at, last_signal_at FROM app.service_state WHERE service_code = ?",
                (rs, row) -> state(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4),
                        rs.getLong(5), rs.getLong(6), rs.getTimestamp(7).toInstant(),
                        rs.getTimestamp(8).toInstant(), Instant.now()), code);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown or uninitialized service: " + code);
        }
        return rows.getFirst();
    }

    @GetMapping("/history/services/{code}")
    public HistoryPage history(@PathVariable String code, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (page < 0 || size < 1 || size > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page or size out of range");
        }
        Period period = period(from, to);
        Integer exists = jdbc.query("SELECT 1 FROM app.service_state WHERE service_code = ?",
                rs -> rs.next() ? 1 : null, code);
        if (exists == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown or uninitialized service: " + code);
        }
        long total = jdbc.queryForObject("SELECT count(*) FROM app.applied_movement WHERE service_code = ? "
                        + "AND applied_at >= ? AND applied_at < ?", Long.class, code, at(period.from()), at(period.to()));
        List<HistoryEntry> items = jdbc.query("SELECT event_id, event_type, service_code, occurred_at, applied_at, "
                        + "state_version FROM app.applied_movement WHERE service_code = ? AND applied_at >= ? "
                        + "AND applied_at < ? ORDER BY applied_at DESC, state_version DESC LIMIT ? OFFSET ?",
                (rs, row) -> new HistoryEntry((UUID) rs.getObject(1), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toInstant(), rs.getTimestamp(5).toInstant(), rs.getLong(6)),
                code, at(period.from()), at(period.to()), size, (long) page * size);
        return new HistoryPage(items, page, size, total);
    }

    private ServiceState state(String code, int physical, int opened, int occupied, long sequence,
            long version, Instant updated, Instant signal, Instant now) {
        String freshness = signal.plus(staleAfter).isBefore(now) ? "STALE" : "CURRENT";
        return new ServiceState(code, version, updated, freshness, physical, opened, occupied,
                opened - occupied, opened == 0 ? 0 : occupied * 100.0 / opened, sequence, null);
    }

    private long count(String code, String type, Period period) {
        if (code == null) {
            return jdbc.queryForObject("SELECT count(*) FROM app.applied_movement WHERE event_type = ? "
                    + "AND applied_at >= ? AND applied_at < ?", Long.class, type, at(period.from()), at(period.to()));
        }
        return jdbc.queryForObject("SELECT count(*) FROM app.applied_movement WHERE service_code = ? "
                + "AND event_type = ? AND applied_at >= ? AND applied_at < ?",
                Long.class, code, type, at(period.from()), at(period.to()));
    }

    private OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private Period period(Instant from, Instant to) {
        Instant start = from == null ? Instant.EPOCH : from;
        Instant end = to == null ? Instant.now() : to;
        if (!start.isBefore(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must precede to");
        }
        return new Period(start, end);
    }

    private record Period(Instant from, Instant to) {
    }

    public record ServiceState(String serviceCode, long stateVersion, Instant updatedAt, String freshness,
            int physicalBeds, int openedBeds, int occupiedBeds, int availableBeds, double occupancyRate,
            long lastSequence, Integer pendingRequests) {
    }

    public record Dashboard(Instant generatedAt, List<ServiceState> services, Instant from, Instant to,
            long admissions, long discharges) {
    }

    public record HistoryEntry(UUID eventId, String eventType, String serviceCode, Instant occurredAt,
            Instant appliedAt, long stateVersion) {
    }

    public record HistoryPage(List<HistoryEntry> items, int page, int size, long totalItems) {
    }
}
