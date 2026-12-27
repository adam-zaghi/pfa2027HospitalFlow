package fr.hospitalflow.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
class ActivityServiceApplicationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17.12");

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ActivityProcessor processor;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ActivityController controller;

    @Autowired
    private ForecastController forecasts;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaListeners;

    @MockitoBean
    private ReferenceCatalog references;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("hospitalflow.forecast.internal-token", () -> "test-forecast-token");
    }

    @BeforeEach
    void resetActivity() {
        jdbc.update("DELETE FROM app.forecast");
        jdbc.update("DELETE FROM app.applied_movement");
        jdbc.update("DELETE FROM app.service_state");
        when(references.physicalBeds("MED")).thenReturn(3);
    }

    @Test
    void startsWithItsOwnPostgresDatabase() {
        assertThat(applicationContext).isNotNull();
        assertThat(kafkaListeners.getListenerContainers()).hasSize(1);
    }

    @Test
    void admissionIncreasesOccupancy() {
        initialize();
        assertThat(processor.process("MED", event("ADMISSION", 2, "{\"stayId\":\"" + UUID.randomUUID() + "\"}")))
                .isEqualTo("APPLIED");
        assertThat(occupancy()).isEqualTo(1);
    }

    @Test
    void dischargeDecreasesOccupancy() {
        String stayId = UUID.randomUUID().toString();
        assertThat(processor.process("MED", event("INITIAL_STATE", 1,
                "{\"openedBeds\":2,\"activeStayIds\":[\"" + stayId + "\"],\"pendingRequestIds\":[]}")))
                .isEqualTo("APPLIED");
        assertThat(processor.process("MED", event("DISCHARGE", 2, "{\"stayId\":\"" + stayId + "\"}")))
                .isEqualTo("APPLIED");
        assertThat(occupancy()).isZero();
    }

    @Test
    void duplicateEventDoesNotChangeOccupancy() {
        initialize();
        String admission = event("ADMISSION", 2, "{\"stayId\":\"" + UUID.randomUUID() + "\"}");
        assertThat(processor.process("MED", admission)).isEqualTo("APPLIED");
        assertThat(processor.process("MED", admission)).isEqualTo("DUPLICATE");
        assertThat(occupancy()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.applied_movement", Integer.class)).isEqualTo(2);
    }

    @Test
    void capacityOverflowDoesNotChangeOccupancy() {
        String stayId = UUID.randomUUID().toString();
        assertThat(processor.process("MED", event("INITIAL_STATE", 1,
                "{\"openedBeds\":1,\"activeStayIds\":[\"" + stayId + "\"],\"pendingRequestIds\":[]}")))
                .isEqualTo("APPLIED");
        assertThat(processor.process("MED", event("ADMISSION", 2, "{\"stayId\":\"" + UUID.randomUUID() + "\"}")))
                .isEqualTo("REJECTED_CAPACITY");
        assertThat(occupancy()).isEqualTo(1);
    }

    @Test
    void missingSequenceIsDeferred() {
        initialize();
        assertThat(processor.process("MED", event("ADMISSION", 3, "{\"stayId\":\"" + UUID.randomUUID() + "\"}")))
                .isEqualTo("DEFERRED_SEQUENCE_GAP");
        assertThat(occupancy()).isZero();
    }

    @Test
    void repeatedInitialStateDoesNotResetActiveState() {
        initialize();
        processor.process("MED", event("ADMISSION", 2, "{\"stayId\":\"" + UUID.randomUUID() + "\"}"));
        assertThat(processor.process("MED", event("INITIAL_STATE", 3,
                "{\"openedBeds\":2,\"activeStayIds\":[],\"pendingRequestIds\":[]}")))
                .isEqualTo("REJECTED_REINITIALIZATION");
        assertThat(occupancy()).isEqualTo(1);
    }

    @Test
    void heartbeatDoesNotChangeOccupancyOrSequence() {
        initialize();
        assertThat(processor.process("MED", event("HEARTBEAT", 0, "{}"))).isEqualTo("HEARTBEAT");
        assertThat(occupancy()).isZero();
        assertThat(jdbc.queryForObject("SELECT last_sequence FROM app.service_state WHERE service_code = 'MED'",
                Long.class)).isEqualTo(1);
    }

    @Test
    void dashboardCountsOnlyAppliedMovementsInRequestedPeriod() {
        initialize();
        Instant from = Instant.now().minusSeconds(1);
        String stayId = UUID.randomUUID().toString();
        processor.process("MED", event("ADMISSION", 2, "{\"stayId\":\"" + stayId + "\"}"));
        processor.process("MED", event("DISCHARGE", 3, "{\"stayId\":\"" + stayId + "\"}"));
        ActivityController.Dashboard dashboard = controller.dashboard(from, Instant.now().plusSeconds(1));
        assertThat(dashboard.admissions()).isEqualTo(1);
        assertThat(dashboard.discharges()).isEqualTo(1);
        assertThat(dashboard.services().getFirst().availableBeds()).isEqualTo(2);
        assertThat(dashboard.services().getFirst().occupancyRate()).isZero();
    }

    @Test
    void forecastIsStoredSeparatelyAndRetryIsIdempotent() {
        initialize();
        Instant asOf = Instant.now().minusSeconds(1);
        var estimates = List.of(
                new ForecastController.ForecastEstimate(15, BigDecimal.ONE),
                new ForecastController.ForecastEstimate(30, BigDecimal.ONE),
                new ForecastController.ForecastEstimate(45, BigDecimal.ONE),
                new ForecastController.ForecastEstimate(60, BigDecimal.ONE));
        var request = new ForecastController.ForecastSubmission(asOf, "persistence-v1", UUID.randomUUID(), estimates);
        var first = forecasts.submit("MED", "Bearer test-forecast-token", request);
        var retry = forecasts.submit("MED", "Bearer test-forecast-token", request);
        assertThat(first.getStatusCode().value()).isEqualTo(201);
        assertThat(retry.getStatusCode().value()).isEqualTo(200);
        assertThat(retry.getBody()).isEqualTo(first.getBody());
        assertThat(forecasts.latest("MED")).isEqualTo(first.getBody());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.forecast", Integer.class)).isEqualTo(1);
        assertThat(occupancy()).isZero();
    }

    @Test
    void forecastWithSameIdentityAndDifferentResultIsRejected() {
        initialize();
        Instant asOf = Instant.now().minusSeconds(1);
        var estimates = List.of(15, 30, 45, 60).stream()
                .map(horizon -> new ForecastController.ForecastEstimate(horizon, BigDecimal.ONE)).toList();
        UUID runId = UUID.randomUUID();
        forecasts.submit("MED", "Bearer test-forecast-token",
                new ForecastController.ForecastSubmission(asOf, "persistence-v1", runId, estimates));
        var changed = List.of(15, 30, 45, 60).stream()
                .map(horizon -> new ForecastController.ForecastEstimate(horizon, BigDecimal.valueOf(2))).toList();
        assertThatThrownBy(() -> forecasts.submit("MED", "Bearer test-forecast-token",
                new ForecastController.ForecastSubmission(asOf, "persistence-v1", runId, changed)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.forecast", Integer.class)).isEqualTo(1);
    }

    @Test
    void forecastSubmissionRequiresInternalToken() {
        initialize();
        var estimates = List.of(15, 30, 45, 60).stream()
                .map(horizon -> new ForecastController.ForecastEstimate(horizon, BigDecimal.ONE)).toList();
        var request = new ForecastController.ForecastSubmission(
                Instant.now().minusSeconds(1), "persistence-v1", UUID.randomUUID(), estimates);
        assertThatThrownBy(() -> forecasts.submit("MED", null, request))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.forecast", Integer.class)).isZero();
    }

    private void initialize() {
        assertThat(processor.process("MED", event("INITIAL_STATE", 1,
                "{\"openedBeds\":2,\"activeStayIds\":[],\"pendingRequestIds\":[]}")))
                .isEqualTo("APPLIED");
    }

    private int occupancy() {
        return jdbc.queryForObject("SELECT occupied_beds FROM app.service_state WHERE service_code = 'MED'", Integer.class);
    }

    private String event(String type, int sequence, String payload) {
        return "{\"schemaVersion\":\"1.0.0\",\"eventId\":\"" + UUID.randomUUID()
                + "\",\"traceId\":\"" + UUID.randomUUID() + "\",\"sourceId\":\"SIM-MED\","
                + "\"serviceCode\":\"MED\",\"sequence\":" + (sequence == 0 ? "null" : sequence) + ",\"eventType\":\"" + type
                + "\",\"occurredAt\":\"" + Instant.now() + "\",\"payload\":" + payload + "}";
    }
}
