package fr.hospitalflow.quality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.hospitalflow.quality.dto.ProcessingOutcome;
import fr.hospitalflow.quality.exception.QualityOutboxPublicationException;
import fr.hospitalflow.quality.messaging.QualityOutboxDeliveryService;
import fr.hospitalflow.quality.service.QualityEventProcessingService;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "hospitalflow.quality.outbox.enabled=false"
})
class QualityServiceApplicationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17.12");

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private QualityEventProcessingService processingService;

    @Autowired
    private QualityEventsController eventsController;

    @Autowired
    private QualityOutboxDeliveryService outboxDeliveryService;

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void clearQualityData() {
        jdbcTemplate.update("DELETE FROM app.quality_outbox");
        jdbcTemplate.update("DELETE FROM app.quality_processing");
    }

    @Test
    void startsWithItsOwnPostgresDatabase() {
        assertThat(applicationContext).isNotNull();
    }

    @Test
    void persistsAcceptedEventAndQueuesItOnlyOnce() {
        String event = validAdmissionEvent();
        ConsumerRecord<String, String> original =
                new ConsumerRecord<>("hospital.raw.v1", 0, 10L, "MED", event);

        ProcessingOutcome first = processingService.process(original);
        ProcessingOutcome redelivery = processingService.process(original);
        ProcessingOutcome duplicateEventId = processingService.process(
                new ConsumerRecord<>("hospital.raw.v1", 0, 11L, "MED", event));

        assertThat(first.status()).isEqualTo("ACCEPTED");
        assertThat(redelivery.status()).isEqualTo("ALREADY_PROCESSED");
        assertThat(duplicateEventId.status()).isEqualTo("ACCEPTED");
        assertThat(duplicateEventId.deduplicated()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.quality_processing WHERE status = 'ACCEPTED'", Integer.class))
                .isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.quality_outbox", Integer.class))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT service_code FROM app.quality_outbox LIMIT 1", String.class))
                .isEqualTo("MED");
    }

    @Test
    void retriesPendingOutboxEventAfterKafkaPublicationFailure() {
        String event = validAdmissionEvent();
        processingService.process(new ConsumerRecord<>("hospital.raw.v1", 0, 20L, "MED", event));

        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("broker unavailable"));
        CompletableFuture<SendResult<String, String>> published = CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(eq("hospital.validated.v1"), eq("MED"), anyString()))
                .thenReturn(failed, published);

        assertThatThrownBy(() -> outboxDeliveryService.deliverPendingEvents())
                .isInstanceOf(QualityOutboxPublicationException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.quality_outbox WHERE published_at IS NULL", Integer.class))
                .isEqualTo(1);

        assertThat(outboxDeliveryService.deliverPendingEvents()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.quality_outbox WHERE published_at IS NOT NULL", Integer.class))
                .isEqualTo(1);
        verify(kafkaTemplate, times(2)).send(eq("hospital.validated.v1"), eq("MED"), anyString());
    }

    @Test
    void persistsInvalidEventWithoutQueuingItAsValidated() {
        String invalidEvent = """
                {
                  "schemaVersion": "1.0.0",
                  "eventId": "10000000-0000-4000-8000-000000000003",
                  "traceId": "20000000-0000-4000-8000-000000000003",
                  "sourceId": "SIM-MED",
                  "serviceCode": "UNKNOWN",
                  "sequence": 3,
                  "eventType": "ADMISSION",
                  "occurredAt": "2026-12-13T21:15:00+00:00",
                  "payload": {
                    "stayId": "30000000-0000-4000-8000-000000000003"
                  }
                }
                """;

        ProcessingOutcome outcome = processingService.process(
                new ConsumerRecord<>("hospital.raw.v1", 0, 12L, "UNKNOWN", invalidEvent));

        assertThat(outcome.status()).isEqualTo("REJECTED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT rejection_reason FROM app.quality_processing WHERE source_offset = 12", String.class))
                .isEqualTo("INVALID_SERVICE_CODE");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.quality_outbox", Integer.class))
                .isZero();
    }

    @Test
    void listsValidatedAndRejectedEventsWithTheirRealStatus() {
        processingService.process(new ConsumerRecord<>("hospital.raw.v1", 0, 30L, "MED", validAdmissionEvent()));
        processingService.process(new ConsumerRecord<>("hospital.raw.v1", 0, 31L, "MED", "not-json"));

        var accepted = eventsController.list("MED", "SIM-MED", null, "ACCEPTED", null, null, 0, 10);
        assertThat(accepted.totalItems()).isEqualTo(1);
        assertThat(accepted.items().getFirst().eventType()).isEqualTo("ADMISSION");
        assertThat(accepted.items().getFirst().sequence()).isEqualTo(2);

        var rejected = eventsController.list(null, null, null, "REJECTED", null, null, 0, 10);
        assertThat(rejected.totalItems()).isEqualTo(1);
        assertThat(rejected.items().getFirst().validationErrors()).contains("MALFORMED_JSON");
    }

    private String validAdmissionEvent() {
        return """
                {
                  "schemaVersion": "1.0.0",
                  "eventId": "10000000-0000-4000-8000-000000000002",
                  "traceId": "20000000-0000-4000-8000-000000000002",
                  "sourceId": "SIM-MED",
                  "serviceCode": "MED",
                  "sequence": 2,
                  "eventType": "ADMISSION",
                  "occurredAt": "2026-12-13T21:15:00+00:00",
                  "payload": {
                    "stayId": "30000000-0000-4000-8000-000000000002"
                  }
                }
                """;
    }
}
