import json
import random
import sys
import tempfile
import types
import unittest
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable
from unittest.mock import patch

from jsonschema import Draft202012Validator, FormatChecker

from simulator.events import HospitalSimulator, SERVICES
from simulator.kafka_publisher import KafkaPublisher, TOPIC


REPOSITORY_ROOT = Path(__file__).resolve().parents[3]
SCHEMA_PATH = REPOSITORY_ROOT / "contracts" / "events" / "v1" / "business-event.schema.json"


class FakeMessage:
    def partition(self) -> int:
        return 2

    def offset(self) -> int:
        return 17


class FakeProducer:
    def __init__(self, configuration: dict[str, object]) -> None:
        self.configuration = configuration
        self.records: list[tuple[str, str, str]] = []
        self.flush_timeouts: list[float] = []

    def produce(
        self,
        topic: str,
        key: str,
        value: str,
        on_delivery: Callable[[Any, Any], None],
    ) -> None:
        self.records.append((topic, key, value))
        on_delivery(None, FakeMessage())

    def flush(self, _timeout: float) -> int:
        self.flush_timeouts.append(_timeout)
        return 0


class HospitalSimulatorTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        with SCHEMA_PATH.open(encoding="utf-8") as schema_file:
            schema = json.load(schema_file)
        cls.validator = Draft202012Validator(schema, format_checker=FormatChecker())

    def test_initial_state_and_movements_match_contract_and_capacity(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            simulator = HospitalSimulator(
                Path(temporary_directory) / "state.json",
                initial_occupancy_ratio=0.6,
                rng=random.Random(23),
            )
            initial_events = simulator.pending_events()
            self.assertEqual({event["serviceCode"] for event in initial_events}, set(SERVICES))
            for event in initial_events:
                self.validator.validate(event)
                self.assertEqual(event["eventType"], "INITIAL_STATE")
                self.assertEqual(event["sequence"], 1)
                self.assertEqual(len(event["payload"]["activeStayIds"]), int(SERVICES[event["serviceCode"]] * 0.6))
                self.assertLessEqual(
                    len(event["payload"]["activeStayIds"]),
                    event["payload"]["openedBeds"],
                )

            for event in initial_events:
                simulator.acknowledge_pending(event["eventId"])

            last_sequences = {event["serviceCode"]: event["sequence"] for event in initial_events}
            for _ in range(100):
                event = simulator.create_random_movement()
                self.validator.validate(event)
                self.assertEqual(event["sequence"], last_sequences[event["serviceCode"]] + 1)
                last_sequences[event["serviceCode"]] = event["sequence"]
                service = simulator.state["services"][event["serviceCode"]]
                self.assertGreaterEqual(len(service["activeStayIds"]), 0)
                self.assertLessEqual(len(service["activeStayIds"]), service["openedBeds"])
                simulator.acknowledge_pending(event["eventId"])

    def test_movement_respects_empty_and_full_occupancy(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            empty = HospitalSimulator(
                Path(temporary_directory) / "empty.json",
                initial_occupancy_ratio=0,
                rng=random.Random(1),
            )
            for event in empty.pending_events():
                empty.acknowledge_pending(event["eventId"])
            admission = empty.create_random_movement()
            self.assertEqual(admission["eventType"], "ADMISSION")

            full = HospitalSimulator(
                Path(temporary_directory) / "full.json",
                initial_occupancy_ratio=1,
                rng=random.Random(1),
            )
            for event in full.pending_events():
                full.acknowledge_pending(event["eventId"])
            discharge = full.create_random_movement()
            self.assertEqual(discharge["eventType"], "DISCHARGE")

    def test_does_not_generate_new_movement_while_events_are_pending(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            simulator = HospitalSimulator(Path(temporary_directory) / "state.json")
            with self.assertRaises(RuntimeError):
                simulator.create_random_movement()

    def test_pending_event_and_sequence_survive_restart(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            state_path = Path(temporary_directory) / "state.json"
            first = HospitalSimulator(state_path, rng=random.Random(2))
            for event in first.pending_events():
                first.acknowledge_pending(event["eventId"])
            pending = first.create_random_movement()

            restarted = HospitalSimulator(state_path, rng=random.Random(2))
            self.assertEqual(restarted.pending_events(), [pending])
            restarted.acknowledge_pending(pending["eventId"])
            next_event = restarted.create_random_movement()
            if next_event["serviceCode"] == pending["serviceCode"]:
                self.assertEqual(next_event["sequence"], pending["sequence"] + 1)

    def test_heartbeat_does_not_increment_business_sequence_or_occupancy(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            simulator = HospitalSimulator(Path(temporary_directory) / "state.json")
            for event in simulator.pending_events():
                simulator.acknowledge_pending(event["eventId"])
            service_before = {
                code: (service["sequence"], list(service["activeStayIds"]))
                for code, service in simulator.state["services"].items()
            }

            self.assertEqual(
                simulator.create_due_heartbeats(datetime.now(timezone.utc), 30),
                len(SERVICES),
            )
            heartbeats = simulator.pending_events()
            self.assertEqual(len(heartbeats), len(SERVICES))
            for event in heartbeats:
                self.validator.validate(event)
                self.assertEqual(event["eventType"], "HEARTBEAT")
                self.assertIsNone(event["sequence"])
                simulator.acknowledge_pending(event["eventId"])
            self.assertEqual(
                simulator.create_due_heartbeats(datetime.now(timezone.utc), 30),
                0,
            )
            for code, service in simulator.state["services"].items():
                self.assertEqual((service["sequence"], service["activeStayIds"]), service_before[code])

    def test_publisher_sends_service_code_as_key(self) -> None:
        fake_module = types.ModuleType("confluent_kafka")
        setattr(fake_module, "Producer", FakeProducer)
        with patch.dict(sys.modules, {"confluent_kafka": fake_module}):
            publisher = KafkaPublisher("localhost:9092")
            event = {
                "eventId": "10000000-0000-4000-8000-000000000001",
                "serviceCode": "MED",
                "eventType": "ADMISSION",
            }
            publisher.publish(event)

        self.assertEqual(publisher.producer.records[0][0], TOPIC)
        self.assertEqual(publisher.producer.records[0][1], "MED")
        self.assertEqual(json.loads(publisher.producer.records[0][2]), event)


if __name__ == "__main__":
    unittest.main()
