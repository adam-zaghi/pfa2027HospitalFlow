package fr.hospitalflow.quality.service;

import fr.hospitalflow.quality.dto.EventValidationResult;
import fr.hospitalflow.quality.dto.ValidationError;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Service
public class BusinessEventValidator {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final Pattern SOURCE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{1,128}$");
    private static final Set<String> SERVICE_CODES = Set.of("MED", "SUR", "PED");
    private static final Set<String> EVENT_TYPES = Set.of(
            "INITIAL_STATE",
            "ADMISSION",
            "DISCHARGE",
            "REQUEST_CREATED",
            "REQUEST_CANCELLED",
            "CAPACITY_CHANGED",
            "HEARTBEAT");
    private static final Set<String> ENVELOPE_FIELDS = Set.of(
            "schemaVersion",
            "eventId",
            "correctsEventId",
            "traceId",
            "sourceId",
            "serviceCode",
            "sequence",
            "eventType",
            "occurredAt",
            "payload");

    private final ObjectMapper objectMapper;

    public BusinessEventValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public EventValidationResult validate(String rawEvent) {
        List<ValidationError> errors = new ArrayList<>();
        if (rawEvent == null || rawEvent.isBlank()) {
            return invalid(null, null, null, null, "MALFORMED_JSON", "Message is empty.");
        }

        JsonNode parsed;
        try {
            parsed = objectMapper.readTree(rawEvent);
        } catch (JacksonException exception) {
            return invalid(null, null, null, null, "MALFORMED_JSON", "Message is not valid JSON.");
        }
        if (parsed == null || !parsed.isObject()) {
            return invalid(null, null, null, null, "INVALID_ENVELOPE", "Event envelope must be a JSON object.");
        }

        ObjectNode event = ((ObjectNode) parsed).deepCopy();
        rejectUnknownFields(event, ENVELOPE_FIELDS, "envelope", errors);
        trimText(event, "schemaVersion");
        trimText(event, "eventId");
        trimText(event, "correctsEventId");
        trimText(event, "traceId");
        trimText(event, "sourceId");
        trimText(event, "serviceCode");
        trimText(event, "eventType");
        trimText(event, "occurredAt");

        if (!"1.0.0".equals(textValue(event, "schemaVersion"))) {
            add(errors, "UNKNOWN_SCHEMA_VERSION", "schemaVersion must be 1.0.0.");
        }
        UUID eventId = validateUuid(event, "eventId", true, errors);
        validateUuid(event, "correctsEventId", false, errors);
        UUID traceId = validateUuid(event, "traceId", true, errors);

        String sourceId = textValue(event, "sourceId");
        if (sourceId == null || !SOURCE_ID_PATTERN.matcher(sourceId).matches()) {
            add(errors, "INVALID_SOURCE_ID", "sourceId must contain 1 to 128 permitted characters.");
        }

        String serviceCode = textValue(event, "serviceCode");
        if (serviceCode == null || !SERVICE_CODES.contains(serviceCode)) {
            add(errors, "INVALID_SERVICE_CODE", "serviceCode must be MED, SUR, or PED.");
        }

        String eventType = textValue(event, "eventType");
        if (eventType == null || !EVENT_TYPES.contains(eventType)) {
            add(errors, "UNSUPPORTED_EVENT_TYPE", "eventType is not supported by business-event v1.");
        }

        validateSequence(event, eventType, errors);
        validateOccurredAt(event, errors);

        JsonNode payloadNode = event.get("payload");
        if (payloadNode == null || !payloadNode.isObject()) {
            add(errors, "INVALID_PAYLOAD", "payload must be a JSON object.");
        } else if (eventType != null && EVENT_TYPES.contains(eventType)) {
            validatePayload(eventType, (ObjectNode) payloadNode, errors);
        }

        return new EventValidationResult(
                errors.isEmpty(),
                errors.isEmpty() ? event : null,
                eventId,
                traceId,
                serviceCode,
                errors);
    }

    private void validatePayload(String eventType, ObjectNode payload, List<ValidationError> errors) {
        switch (eventType) {
            case "INITIAL_STATE" -> {
                rejectUnknownFields(payload, Set.of("openedBeds", "activeStayIds", "pendingRequestIds"), "payload", errors);
                validateNonNegativeInteger(payload, "openedBeds", true, errors);
                validateUuidArray(payload, "activeStayIds", true, errors);
                validateUuidArray(payload, "pendingRequestIds", false, errors);
            }
            case "ADMISSION" -> {
                rejectUnknownFields(payload, Set.of("stayId", "requestId"), "payload", errors);
                validateUuid(payload, "stayId", true, errors);
                validateUuid(payload, "requestId", false, errors);
            }
            case "DISCHARGE" -> {
                rejectUnknownFields(payload, Set.of("stayId"), "payload", errors);
                validateUuid(payload, "stayId", true, errors);
            }
            case "REQUEST_CREATED", "REQUEST_CANCELLED" -> {
                rejectUnknownFields(payload, Set.of("requestId"), "payload", errors);
                validateUuid(payload, "requestId", true, errors);
            }
            case "CAPACITY_CHANGED" -> {
                rejectUnknownFields(payload, Set.of("openedBeds"), "payload", errors);
                validateNonNegativeInteger(payload, "openedBeds", true, errors);
            }
            case "HEARTBEAT" -> {
                rejectUnknownFields(payload, Set.of(), "payload", errors);
            }
            default -> throw new IllegalStateException("Unsupported validated event type: " + eventType);
        }
    }

    private void validateSequence(ObjectNode event, String eventType, List<ValidationError> errors) {
        JsonNode sequence = event.get("sequence");
        if (sequence == null) {
            add(errors, "MISSING_FIELD", "sequence is required.");
        } else if ("HEARTBEAT".equals(eventType)) {
            if (!sequence.isNull()) {
                add(errors, "INVALID_SEQUENCE", "HEARTBEAT sequence must be null.");
            }
        } else if (!sequence.isIntegralNumber() || sequence.bigIntegerValue().signum() < 1) {
            add(errors, "INVALID_SEQUENCE", "Business event sequence must be a positive integer.");
        }
    }

    private void validateOccurredAt(ObjectNode event, List<ValidationError> errors) {
        String occurredAt = textValue(event, "occurredAt");
        if (occurredAt == null) {
            add(errors, "INVALID_OCCURRED_AT", "occurredAt must be an ISO 8601 timestamp with an offset.");
            return;
        }
        try {
            OffsetDateTime.parse(occurredAt);
        } catch (DateTimeParseException exception) {
            add(errors, "INVALID_OCCURRED_AT", "occurredAt must be an ISO 8601 timestamp with an offset.");
        }
    }

    private void validateNonNegativeInteger(
            ObjectNode object,
            String field,
            boolean required,
            List<ValidationError> errors) {
        JsonNode value = object.get(field);
        if (value == null) {
            if (required) {
                add(errors, "MISSING_FIELD", field + " is required.");
            }
        } else if (!value.isIntegralNumber() || value.bigIntegerValue().signum() < 0) {
            add(errors, "INVALID_INTEGER", field + " must be a non-negative integer.");
        }
    }

    private void validateUuidArray(
            ObjectNode object,
            String field,
            boolean required,
            List<ValidationError> errors) {
        JsonNode values = object.get(field);
        if (values == null) {
            if (required) {
                add(errors, "MISSING_FIELD", field + " is required.");
            }
            return;
        }
        if (!values.isArray()) {
            add(errors, "INVALID_UUID_ARRAY", field + " must be an array of UUIDs.");
            return;
        }
        List<JsonNode> originalValues = new ArrayList<>();
        values.forEach(value -> originalValues.add(value.deepCopy()));
        ArrayNode normalizedValues = object.putArray(field);
        for (JsonNode value : originalValues) {
            if (value.isTextual()) {
                normalizedValues.add(value.textValue().trim());
            } else {
                normalizedValues.add(value);
            }
        }
        values = normalizedValues;

        Set<String> uniqueValues = new HashSet<>();
        for (JsonNode value : values) {
            if (!value.isTextual() || !isUuid(value.textValue())) {
                add(errors, "INVALID_UUID", field + " must contain only UUID strings.");
            } else if (!uniqueValues.add(value.textValue())) {
                add(errors, "DUPLICATE_ARRAY_VALUE", field + " values must be unique.");
            }
        }
    }

    private UUID validateUuid(ObjectNode object, String field, boolean required, List<ValidationError> errors) {
        JsonNode value = object.get(field);
        if (value == null) {
            if (required) {
                add(errors, "MISSING_FIELD", field + " is required.");
            }
            return null;
        }
        if (!value.isTextual()) {
            add(errors, "INVALID_UUID", field + " must be a UUID string.");
            return null;
        }
        String normalized = value.textValue().trim();
        object.put(field, normalized);
        if (!isUuid(normalized)) {
            add(errors, "INVALID_UUID", field + " must be a UUID string.");
            return null;
        }
        return UUID.fromString(normalized);
    }

    private boolean isUuid(String value) {
        return UUID_PATTERN.matcher(value).matches();
    }

    private void rejectUnknownFields(
            ObjectNode object,
            Set<String> allowedFields,
            String objectName,
            List<ValidationError> errors) {
        object.properties().forEach(property -> {
            String field = property.getKey();
            if (!allowedFields.contains(field)) {
                add(errors, "UNEXPECTED_FIELD", objectName + " contains unsupported field " + field + ".");
            }
        });
    }

    private void trimText(ObjectNode object, String field) {
        JsonNode value = object.get(field);
        if (value != null && value.isTextual()) {
            object.put(field, value.textValue().trim());
        }
    }

    private String textValue(ObjectNode object, String field) {
        JsonNode value = object.get(field);
        return value != null && value.isTextual() ? value.textValue() : null;
    }

    private void add(List<ValidationError> errors, String code, String message) {
        errors.add(new ValidationError(code, message));
    }

    private EventValidationResult invalid(
            JsonNode normalizedEvent,
            UUID eventId,
            UUID traceId,
            String serviceCode,
            String code,
            String message) {
        return new EventValidationResult(
                false,
                normalizedEvent,
                eventId,
                traceId,
                serviceCode,
                List.of(new ValidationError(code, message)));
    }
}
