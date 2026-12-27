package fr.hospitalflow.activity;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@RestController
public class ForecastController {

    private static final Set<String> SERVICE_CODES = Set.of("MED", "SUR", "PED");
    private static final Set<Integer> HORIZONS = Set.of(15, 30, 45, 60);

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final String internalToken;

    public ForecastController(JdbcTemplate jdbc, ObjectMapper mapper,
            @Value("${hospitalflow.forecast.internal-token:}") String internalToken) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.internalToken = internalToken;
    }

    @PostMapping("/internal/v1/services/{code}/forecasts")
    @Transactional
    public ResponseEntity<Forecast> submit(@PathVariable String code,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ForecastSubmission request) {
        if (internalToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Internal forecast token not configured");
        }
        if (!("Bearer " + internalToken).equals(authorization)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal token");
        }
        validate(code, request);
        Integer exists = jdbc.query("SELECT 1 FROM app.service_state WHERE service_code = ? FOR UPDATE",
                rs -> rs.next() ? 1 : null, code);
        if (exists == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown or uninitialized service: " + code);
        }
        List<ForecastEstimate> estimates = request.estimates().stream()
                .sorted(Comparator.comparingInt(ForecastEstimate::horizonMinutes)).toList();
        Instant asOf = request.asOf().truncatedTo(ChronoUnit.MICROS);
        String estimatesJson = mapper.writeValueAsString(estimates);
        List<Forecast> prior = find(code, asOf, request.modelVersion());
        if (!prior.isEmpty()) {
            Forecast forecast = prior.getFirst();
            if (!forecast.inferenceRunId().equals(request.inferenceRunId())
                    || !forecast.estimates().equals(estimates)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Forecast identity already has different content");
            }
            return ResponseEntity.ok(forecast);
        }
        UUID id = UUID.randomUUID();
        Instant generatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        jdbc.update("INSERT INTO app.forecast (forecast_id, service_code, as_of, generated_at, model_version, "
                        + "inference_run_id, estimates) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)",
                id, code, Timestamp.from(asOf), Timestamp.from(generatedAt), request.modelVersion(),
                request.inferenceRunId(), estimatesJson);
        return ResponseEntity.status(HttpStatus.CREATED).body(new Forecast(id, code, asOf, generatedAt,
                request.modelVersion(), request.inferenceRunId(), estimates));
    }

    @GetMapping("/api/services/{code}/forecasts/latest")
    public Forecast latest(@PathVariable String code) {
        if (!SERVICE_CODES.contains(code)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown service: " + code);
        }
        List<Forecast> rows = jdbc.query("SELECT forecast_id, service_code, as_of, generated_at, model_version, "
                        + "inference_run_id, estimates::text FROM app.forecast WHERE service_code = ? "
                        + "ORDER BY as_of DESC, generated_at DESC LIMIT 1", this::mapForecast, code);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No forecast available for " + code);
        }
        return rows.getFirst();
    }

    private List<Forecast> find(String code, Instant asOf, String modelVersion) {
        return jdbc.query("SELECT forecast_id, service_code, as_of, generated_at, model_version, "
                        + "inference_run_id, estimates::text FROM app.forecast "
                        + "WHERE service_code = ? AND as_of = ? AND model_version = ?",
                this::mapForecast, code, Timestamp.from(asOf), modelVersion);
    }

    private Forecast mapForecast(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        List<ForecastEstimate> estimates = mapper.readValue(rs.getString(7),
                new TypeReference<List<ForecastEstimate>>() {});
        return new Forecast((UUID) rs.getObject(1), rs.getString(2), rs.getTimestamp(3).toInstant(),
                rs.getTimestamp(4).toInstant(), rs.getString(5), (UUID) rs.getObject(6), estimates);
    }

    private void validate(String code, ForecastSubmission request) {
        if (!SERVICE_CODES.contains(code) || request == null || request.asOf() == null
                || request.modelVersion() == null || request.modelVersion().isBlank()
                || request.modelVersion().length() > 128 || request.inferenceRunId() == null
                || request.estimates() == null || request.estimates().size() != 4
                || request.asOf().isAfter(Instant.now())
                || request.estimates().stream().anyMatch(estimate -> estimate == null
                    || estimate.horizonMinutes() == null || !HORIZONS.contains(estimate.horizonMinutes())
                    || estimate.occupiedBeds() == null || estimate.occupiedBeds().signum() < 0)
                || request.estimates().stream().map(ForecastEstimate::horizonMinutes).distinct().count() != 4) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid forecast submission");
        }
    }

    public record ForecastSubmission(Instant asOf, String modelVersion, UUID inferenceRunId,
            List<ForecastEstimate> estimates) {
    }

    public record ForecastEstimate(Integer horizonMinutes, BigDecimal occupiedBeds) {
    }

    public record Forecast(UUID forecastId, String serviceCode, Instant asOf, Instant generatedAt,
            String modelVersion, UUID inferenceRunId, List<ForecastEstimate> estimates) {
    }
}
