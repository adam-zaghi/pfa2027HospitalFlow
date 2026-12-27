import json
from pathlib import Path

import yaml
from jsonschema import Draft202012Validator, FormatChecker


ROOT = Path(__file__).resolve().parent
EVENTS_V1 = ROOT / "events" / "v1"
BUSINESS_SCHEMA_PATH = EVENTS_V1 / "business-event.schema.json"
EXPECTED_EVENT_TYPES = {
    "INITIAL_STATE",
    "ADMISSION",
    "DISCHARGE",
    "REQUEST_CREATED",
    "REQUEST_CANCELLED",
    "CAPACITY_CHANGED",
    "HEARTBEAT",
}


def load_json(path: Path) -> object:
    with path.open(encoding="utf-8") as file:
        return json.load(file)


def validate_example(validator: Draft202012Validator, path: Path) -> object:
    instance = load_json(path)
    errors = sorted(validator.iter_errors(instance), key=lambda error: list(error.absolute_path))
    if errors:
        details = "; ".join(error.message for error in errors)
        raise ValueError(f"{path.relative_to(ROOT)}: {details}")
    return instance


def validate_openapi(path: Path) -> None:
    with path.open(encoding="utf-8") as file:
        spec = yaml.safe_load(file)
    if not isinstance(spec, dict) or spec.get("openapi") != "3.1.0":
        raise ValueError(f"{path.relative_to(ROOT)} must be an OpenAPI 3.1.0 document.")
    if not isinstance(spec.get("info"), dict) or not isinstance(spec.get("paths"), dict):
        raise ValueError(f"{path.relative_to(ROOT)} must define info and paths objects.")

    operation_ids: set[str] = set()
    methods = {"get", "put", "post", "delete", "patch", "options", "head", "trace"}
    for path_item in spec["paths"].values():
        if not isinstance(path_item, dict):
            raise ValueError(f"{path.relative_to(ROOT)} contains a malformed path item.")
        for method, operation in path_item.items():
            if method.lower() not in methods:
                continue
            if not isinstance(operation, dict) or not isinstance(operation.get("operationId"), str):
                raise ValueError(f"{path.relative_to(ROOT)} has an operation without operationId.")
            if not isinstance(operation.get("x-owner"), str):
                raise ValueError(f"{path.relative_to(ROOT)} operation is missing x-owner.")
            operation_id = operation["operationId"]
            if operation_id in operation_ids:
                raise ValueError(f"{path.relative_to(ROOT)} duplicates operationId {operation_id}.")
            operation_ids.add(operation_id)
            if not isinstance(operation.get("responses"), dict) or not operation["responses"]:
                raise ValueError(f"{path.relative_to(ROOT)} operation {operation_id} has no responses.")

    def check_references(value: object) -> None:
        if isinstance(value, dict):
            reference = value.get("$ref")
            if isinstance(reference, str) and reference.startswith("#/"):
                target: object = spec
                for token in reference[2:].split("/"):
                    token = token.replace("~1", "/").replace("~0", "~")
                    if not isinstance(target, dict) or token not in target:
                        raise ValueError(f"{path.relative_to(ROOT)} has unresolved reference {reference}.")
                    target = target[token]
            for child in value.values():
                check_references(child)
        elif isinstance(value, list):
            for child in value:
                check_references(child)

    check_references(spec)
    required_paths = {
        "/api/reference/services",
        "/api/reference/services/{code}",
        "/api/dashboard",
        "/api/dashboard/services/{code}/state",
        "/api/events",
        "/api/quality/anomalies",
        "/api/history/services/{code}",
        "/internal/v1/services/{code}/prediction-input",
        "/internal/v1/services/{code}/forecasts",
        "/api/services/{code}/forecasts/latest",
    }
    missing_paths = required_paths - spec["paths"].keys()
    if missing_paths:
        raise ValueError(f"{path.relative_to(ROOT)} is missing paths: {', '.join(sorted(missing_paths))}")

    forecast_schema = {
        "$schema": "https://json-schema.org/draft/2020-12/schema",
        "components": {"schemas": spec.get("components", {}).get("schemas", {})},
        "$ref": "#/components/schemas/ForecastEstimates",
    }
    forecast_validator = Draft202012Validator(
        forecast_schema,
        format_checker=FormatChecker(),
    )
    valid_horizons = [
        {"horizonMinutes": 15, "occupiedBeds": 12.5},
        {"horizonMinutes": 30, "occupiedBeds": 13},
        {"horizonMinutes": 45, "occupiedBeds": 14},
        {"horizonMinutes": 60, "occupiedBeds": 15},
    ]
    if not forecast_validator.is_valid(valid_horizons):
        raise ValueError(f"{path.relative_to(ROOT)} rejects the four forecast horizons.")
    duplicated_horizon = [
        {"horizonMinutes": 15, "occupiedBeds": 12.5},
        {"horizonMinutes": 15, "occupiedBeds": 13},
        {"horizonMinutes": 45, "occupiedBeds": 14},
        {"horizonMinutes": 60, "occupiedBeds": 15},
    ]
    if forecast_validator.is_valid(duplicated_horizon):
        raise ValueError(f"{path.relative_to(ROOT)} accepts a duplicated forecast horizon.")


def main() -> None:
    schema_paths = sorted(EVENTS_V1.glob("*.schema.json"))
    if not schema_paths:
        raise ValueError("No versioned event schemas were found.")

    for path in schema_paths:
        schema = load_json(path)
        Draft202012Validator.check_schema(schema)

    business_schema = load_json(BUSINESS_SCHEMA_PATH)
    business_validator = Draft202012Validator(
        business_schema,
        format_checker=FormatChecker(),
    )
    reference_validator = Draft202012Validator(
        load_json(EVENTS_V1 / "reference-changed.schema.json"),
        format_checker=FormatChecker(),
    )

    valid_dir = EVENTS_V1 / "examples" / "valid"
    valid_types: set[str] = set()
    valid_paths = sorted(valid_dir.glob("*.json"))
    expected_legacy_names = {
        "reference-service-updated-legacy.json",
        "data-source-deactivated-legacy.json",
    }
    missing_legacy_examples = expected_legacy_names - {path.name for path in valid_paths}
    if missing_legacy_examples:
        raise ValueError(f"Missing legacy reference examples: {', '.join(sorted(missing_legacy_examples))}")
    for path in valid_paths:
        validator = reference_validator if path.name.endswith("-legacy.json") else business_validator
        instance = validate_example(validator, path)
        if validator is business_validator:
            valid_types.add(instance["eventType"])

    missing_types = EXPECTED_EVENT_TYPES - valid_types
    if missing_types:
        raise ValueError(f"Missing valid examples for event types: {', '.join(sorted(missing_types))}")

    invalid_dir = EVENTS_V1 / "examples" / "invalid"
    invalid_count = 0
    invalid_types: set[str] = set()
    malformed_names: set[str] = set()
    invalid_names = {path.name for path in invalid_dir.glob("*.json")}
    expected_invalid_names = {
        "admission-missing-stay-id.json",
        "unknown-service-code.json",
        "discharge-missing-stay-id.json",
        "capacity-negative-opened-beds.json",
        "unknown-schema-version.json",
        "malformed-message.json",
    }
    missing_invalid_examples = expected_invalid_names - invalid_names
    if missing_invalid_examples:
        raise ValueError(f"Missing required negative examples: {', '.join(sorted(missing_invalid_examples))}")
    for path in sorted(invalid_dir.glob("*.json")):
        try:
            instance = load_json(path)
        except json.JSONDecodeError:
            malformed_names.add(path.name)
            invalid_count += 1
            continue
        errors = list(business_validator.iter_errors(instance))
        if not errors:
            raise ValueError(f"{path.relative_to(ROOT)} unexpectedly passes the business event schema.")
        if instance.get("eventType") in EXPECTED_EVENT_TYPES:
            invalid_types.add(instance["eventType"])
        invalid_count += 1
    missing_invalid_types = EXPECTED_EVENT_TYPES - invalid_types
    if missing_invalid_types:
        raise ValueError(
            f"Missing invalid examples for event types: {', '.join(sorted(missing_invalid_types))}"
        )
    if "malformed-message.json" not in malformed_names:
        raise ValueError("The malformed-message example must contain invalid JSON syntax.")

    semantic_dir = EVENTS_V1 / "examples" / "semantic"
    expected_semantic_names = {"admission-duplicate.json", "discharge-unknown-stay.json"}
    semantic_names = {path.name for path in semantic_dir.glob("*.json")}
    missing_semantic_examples = expected_semantic_names - semantic_names
    if missing_semantic_examples:
        raise ValueError(f"Missing semantic examples: {', '.join(sorted(missing_semantic_examples))}")
    semantic_examples = {
        path.name: validate_example(business_validator, path)
        for path in sorted(semantic_dir.glob("*.json"))
    }
    admission = load_json(valid_dir / "admission.json")
    duplicate = semantic_examples["admission-duplicate.json"]
    if duplicate != admission:
        raise ValueError("The duplicate admission example must be an exact redelivery of the valid admission.")

    openapi_paths = sorted((ROOT / "openapi").glob("*.yaml"))
    if not openapi_paths:
        raise ValueError("No OpenAPI documents were found.")
    for path in openapi_paths:
        validate_openapi(path)

    print(
        f"Contracts valid: {len(schema_paths)} JSON Schemas, "
        f"{len(valid_types)} business event examples, "
        f"{invalid_count} expected-invalid examples, "
        f"{len(semantic_examples)} schema-valid semantic cases, "
        f"{len(openapi_paths)} OpenAPI documents."
    )


if __name__ == "__main__":
    main()
