package fr.hospitalflow.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fr.hospitalflow.reference.messaging.ReferenceOutboxDeliveryService;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "hospitalflow.outbox.enabled=false")
@AutoConfigureMockMvc
class ReferenceServiceApplicationTest {

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17.12");

    @AfterAll
    static void stopPostgres() {
        if (POSTGRES.isRunning()) {
            POSTGRES.stop();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReferenceOutboxDeliveryService outboxDeliveryService;

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        POSTGRES.start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void resetReferenceData() {
        jdbcTemplate.update("DELETE FROM app.reference_outbox");
        jdbcTemplate.update("DELETE FROM app.hospital_data_sources WHERE source_code = 'SIM-MED-ALT'");
        jdbcTemplate.update("""
                UPDATE app.hospital_services
                SET name = CASE code
                    WHEN 'MED' THEN 'Médecine'
                    WHEN 'CHI' THEN 'Chirurgie'
                    WHEN 'PED' THEN 'Pédiatrie'
                    END,
                    version = 0,
                    updated_at = created_at
                """);
        jdbcTemplate.update("UPDATE app.hospital_data_sources SET active = true, updated_at = created_at");
    }

    @Test
    void listsSeededServicesAndSources() throws Exception {
        mockMvc.perform(get("/api/reference/services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].code").value("CHI"))
                .andExpect(jsonPath("$[1].physicalBeds").value(35));

        mockMvc.perform(get("/api/reference/sources/SIM-PED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hospitalServiceCode").value("PED"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void returnsProblemDetailForUnknownService() throws Exception {
        mockMvc.perform(get("/api/reference/services/UNKNOWN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("reference_not_found"));
    }

    @Test
    void updatesNameAndWritesEventToOutboxInSameTransaction() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine interne","version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Médecine interne"))
                .andExpect(jsonPath("$.physicalBeds").value(35))
                .andExpect(jsonPath("$.version").value(1));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app.reference_outbox WHERE event_type = 'HOSPITAL_SERVICE_UPDATED'",
                Integer.class)).isEqualTo(1);

        String eventJson = jdbcTemplate.queryForObject(
                "SELECT event_json FROM app.reference_outbox WHERE service_code = 'MED'",
                String.class);
        JsonNode event = objectMapper.readTree(eventJson);
        assertThat(event.get("eventId").asString()).isNotBlank();
        assertThat(event.get("eventType").asString()).isEqualTo("HOSPITAL_SERVICE_UPDATED");
        assertThat(event.get("serviceCode").asString()).isEqualTo("MED");
        assertThat(event.has("sourceCode")).isFalse();
        assertThat(event.get("version").asLong()).isEqualTo(1);
        assertThat(event.get("occurredAt").asString()).isNotBlank();
        assertThat(event.get("payload").get("name").asString()).isEqualTo("Médecine interne");
    }

    @Test
    void deactivatesSourceAndIncrementsServiceVersion() throws Exception {
        mockMvc.perform(patch("/api/reference/sources/SIM-MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"active":false,"version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.hospitalServiceVersion").value(1));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT event_type FROM app.reference_outbox WHERE source_code = 'SIM-MED'",
                String.class)).isEqualTo("DATA_SOURCE_DEACTIVATED");
        JsonNode event = objectMapper.readTree(jdbcTemplate.queryForObject(
                "SELECT event_json FROM app.reference_outbox WHERE source_code = 'SIM-MED'",
                String.class));
        assertThat(event.get("sourceCode").asString()).isEqualTo("SIM-MED");
        assertThat(event.get("payload").get("active").asBoolean()).isFalse();
        assertThat(event.get("version").asLong()).isEqualTo(1);
    }

    @Test
    void rejectsStaleVersionWithoutChangingReferenceOrCreatingEvent() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine générale","version":9}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_conflict"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT name FROM app.hospital_services WHERE code = 'MED'",
                String.class)).isEqualTo("Médecine");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM app.reference_outbox", Integer.class))
                .isZero();
    }

    @Test
    void rejectsActivatingSecondSourceForOneService() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO app.hospital_data_sources (id, source_code, hospital_service_code, active)
                VALUES ('00000000-0000-0000-0000-000000000004', 'SIM-MED-ALT', 'MED', false)
                """);

        mockMvc.perform(patch("/api/reference/sources/SIM-MED-ALT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"active":true,"version":0}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("active_source_conflict"));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM app.reference_outbox", Integer.class))
                .isZero();
    }

    @Test
    void rejectsInvalidRequestWithProblemDetail() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" ","version":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"))
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    void doesNotCreateOutboxEventWhenNameDoesNotChange() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine","version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM app.reference_outbox", Integer.class))
                .isZero();
    }

    @Test
    void databaseEnforcesUniqueServiceCode() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO app.hospital_services (code, name, physical_beds)
                VALUES ('MED', 'Duplicate', 1)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseEnforcesUniqueSourceCode() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO app.hospital_data_sources (id, source_code, hospital_service_code, active)
                VALUES ('00000000-0000-0000-0000-000000000005', 'SIM-MED', 'MED', false)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseKeepsPhysicalBedCountImmutable() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE app.hospital_services
                SET physical_beds = 36
                WHERE code = 'MED'
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsActivationWhenExpectedVersionIsStale() throws Exception {
        mockMvc.perform(patch("/api/reference/sources/SIM-MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"active":false,"version":8}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_conflict"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT active FROM app.hospital_data_sources WHERE source_code = 'SIM-MED'",
                Boolean.class)).isTrue();
    }

    @Test
    void retriesUnpublishedOutboxEventWithStableEventId() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Médecine interne","version":0}
                        """)).andExpect(status().isOk());

        when(kafkaTemplate.send(eq("hospital.reference.changed.v1"), eq("MED"), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Kafka unavailable")))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertThatThrownBy(() -> outboxDeliveryService.deliverPendingEvents())
                .hasRootCauseInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT published_at IS NULL FROM app.reference_outbox",
                Boolean.class)).isTrue();

        assertThat(outboxDeliveryService.deliverPendingEvents()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT published_at IS NOT NULL FROM app.reference_outbox",
                Boolean.class)).isTrue();

        var eventJsonCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate, times(2))
                .send(eq("hospital.reference.changed.v1"), eq("MED"), eventJsonCaptor.capture());
        assertThat(objectMapper.readTree(eventJsonCaptor.getAllValues().get(0)).get("eventId").asString())
                .isEqualTo(objectMapper.readTree(eventJsonCaptor.getAllValues().get(1)).get("eventId").asString());
    }

    @Test
    void publishesChangesForOneServiceInVersionOrder() throws Exception {
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine interne","version":0}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine polyvalente","version":1}
                                """))
                .andExpect(status().isOk());

        when(kafkaTemplate.send(eq("hospital.reference.changed.v1"), eq("MED"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertThat(outboxDeliveryService.deliverPendingEvents()).isEqualTo(1);
        assertThat(outboxDeliveryService.deliverPendingEvents()).isEqualTo(1);

        var eventJsonCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate, times(2))
                .send(eq("hospital.reference.changed.v1"), eq("MED"), eventJsonCaptor.capture());
        assertThat(objectMapper.readTree(eventJsonCaptor.getAllValues().get(0)).get("version").asLong())
                .isEqualTo(1);
        assertThat(objectMapper.readTree(eventJsonCaptor.getAllValues().get(1)).get("version").asLong())
                .isEqualTo(2);
    }

    @Test
    void providesInternalSnapshotWithoutExposingPersistenceEntities() throws Exception {
        mockMvc.perform(get("/internal/reference/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.services.length()").value(3))
                .andExpect(jsonPath("$.sources.length()").value(3))
                .andExpect(jsonPath("$.services[0].code").value("CHI"));
    }
}
