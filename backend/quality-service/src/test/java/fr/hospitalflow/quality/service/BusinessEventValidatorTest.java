package fr.hospitalflow.quality.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class BusinessEventValidatorTest {

    private final BusinessEventValidator validator = new BusinessEventValidator(new ObjectMapper());

    @Test
    void acceptsValidAdmissionAndTrimsSurroundingWhitespace() {
        var result = validator.validate("""
                {
                  "schemaVersion": "1.0.0",
                  "eventId": "10000000-0000-4000-8000-000000000002",
                  "traceId": "20000000-0000-4000-8000-000000000002",
                  "sourceId": " SIM-MED ",
                  "serviceCode": " MED ",
                  "sequence": 2,
                  "eventType": "ADMISSION",
                  "occurredAt": "2026-12-13T21:15:00+00:00",
                  "payload": {
                    "stayId": "30000000-0000-4000-8000-000000000002"
                  }
                }
                """);

        assertThat(result.accepted()).isTrue();
        assertThat(result.normalizedEvent().get("serviceCode").textValue()).isEqualTo("MED");
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void rejectsInvalidUuidAndUnsupportedServiceCode() {
        var result = validator.validate("""
                {
                  "schemaVersion": "1.0.0",
                  "eventId": "not-a-uuid",
                  "traceId": "20000000-0000-4000-8000-000000000002",
                  "sourceId": "SIM-MED",
                  "serviceCode": "CHI",
                  "sequence": 2,
                  "eventType": "ADMISSION",
                  "occurredAt": "2026-12-13T21:15:00+00:00",
                  "payload": {
                    "stayId": "30000000-0000-4000-8000-000000000002"
                  }
                }
                """);

        assertThat(result.accepted()).isFalse();
        assertThat(result.errors()).extracting("code")
                .contains("INVALID_UUID", "INVALID_SERVICE_CODE");
    }

    @Test
    void rejectsAdmissionWithoutRequiredStayId() {
        var result = validator.validate("""
                {
                  "schemaVersion": "1.0.0",
                  "eventId": "10000000-0000-4000-8000-000000000002",
                  "traceId": "20000000-0000-4000-8000-000000000002",
                  "sourceId": "SIM-MED",
                  "serviceCode": "MED",
                  "sequence": 2,
                  "eventType": "ADMISSION",
                  "occurredAt": "2026-12-13T21:15:00+00:00",
                  "payload": {}
                }
                """);

        assertThat(result.accepted()).isFalse();
        assertThat(result.errors()).extracting("code").contains("MISSING_FIELD");
        assertThat(result.errors()).extracting("message").contains("stayId is required.");
    }
}
