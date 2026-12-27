package fr.hospitalflow.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fr.hospitalflow.reference.messaging.ReferenceOutboxDeliveryService;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "hospitalflow.outbox.enabled=false")
@AutoConfigureMockMvc
class ReferenceOutboxKafkaIntegrationTest {

    private static final String TOPIC = "hospital.reference.changed.v1";
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17.12");
    private static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.1"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReferenceOutboxDeliveryService deliveryService;

    @DynamicPropertySource
    static void infrastructureProperties(DynamicPropertyRegistry registry) {
        POSTGRES.start();
        KAFKA.start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @AfterAll
    static void stopContainers() {
        if (KAFKA.isRunning()) {
            KAFKA.stop();
        }
        if (POSTGRES.isRunning()) {
            POSTGRES.stop();
        }
    }

    @Test
    void publishesOutboxEventToKafkaWithServiceCodeKey() throws Exception {
        jdbcTemplate.update("DELETE FROM app.reference_outbox");
        jdbcTemplate.update("""
                UPDATE app.hospital_services
                SET name = 'Médecine', version = 0, updated_at = created_at
                WHERE code = 'MED'
                """);

        try (AdminClient admin = AdminClient.create(Map.of(
                org.apache.kafka.clients.admin.AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(TOPIC, 3, (short) 1)))
                    .all()
                    .get(10, TimeUnit.SECONDS);
        }

        mockMvc.perform(put("/api/reference/services/MED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Médecine interne","version":0}
                                """))
                .andExpect(status().isOk());

        assertThat(deliveryService.deliverPendingEvents()).isEqualTo(1);

        Map<String, Object> consumerProperties = new HashMap<>();
        consumerProperties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        consumerProperties.put(ConsumerConfig.GROUP_ID_CONFIG, "reference-outbox-test-" + UUID.randomUUID());
        consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumerProperties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties)) {
            consumer.subscribe(List.of(TOPIC));
            ConsumerRecord<String, String> eventRecord = null;
            long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (eventRecord == null && System.nanoTime() < deadline) {
                var records = consumer.poll(Duration.ofMillis(500));
                if (!records.isEmpty()) {
                    eventRecord = records.iterator().next();
                }
            }

            assertThat(eventRecord).isNotNull();
            assertThat(eventRecord.key()).isEqualTo("MED");
            JsonNode event = objectMapper.readTree(eventRecord.value());
            assertThat(event.get("eventType").asString()).isEqualTo("HOSPITAL_SERVICE_UPDATED");
            assertThat(event.get("serviceCode").asString()).isEqualTo("MED");
            assertThat(event.get("version").asLong()).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT published_at IS NOT NULL FROM app.reference_outbox",
                    Boolean.class)).isTrue();
        }
    }
}
