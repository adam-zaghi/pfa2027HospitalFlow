import json
import os
import random
import tempfile
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


SERVICES = {
    "MED": 35,
    "SUR": 30,
    "PED": 25,
}
SCHEMA_VERSION = "1.0.0"
SOURCE_PREFIX = "SIM"


class HospitalSimulator:
    def __init__(
        self,
        state_path: Path,
        initial_occupancy_ratio: float = 0.6,
        rng: random.Random | None = None,
    ) -> None:
        if not 0 <= initial_occupancy_ratio <= 1:
            raise ValueError("initial_occupancy_ratio must be between 0 and 1.")

        self.state_path = state_path
        self.rng = rng or random.Random()
        if state_path.exists():
            self.state = self._load_state()
        else:
            self.state = self._new_state(initial_occupancy_ratio)
            self._queue_initial_states()
            self._save_state()

    def pending_events(self) -> list[dict[str, Any]]:
        return [dict(event) for event in self.state["pendingEvents"]]

    def acknowledge_pending(self, event_id: str) -> None:
        pending = self.state["pendingEvents"]
        if not pending or pending[0]["eventId"] != event_id:
            raise ValueError("Only the first pending event can be acknowledged.")
        pending.pop(0)
        self._save_state()

    def create_random_movement(self) -> dict[str, Any]:
        if self.state["pendingEvents"]:
            raise RuntimeError("Pending events must be published before generating another movement.")

        service_code = self.rng.choice(list(SERVICES))
        service = self.state["services"][service_code]
        active_stay_ids = service["activeStayIds"]
        opened_beds = service["openedBeds"]

        if len(active_stay_ids) == 0:
            event_type = "ADMISSION"
        elif len(active_stay_ids) >= opened_beds:
            event_type = "DISCHARGE"
        else:
            event_type = self.rng.choice(["ADMISSION", "DISCHARGE"])

        if event_type == "ADMISSION":
            stay_id = str(uuid.uuid4())
            active_stay_ids.append(stay_id)
            payload: dict[str, Any] = {"stayId": stay_id}
        else:
            stay_id = self.rng.choice(active_stay_ids)
            active_stay_ids.remove(stay_id)
            payload = {"stayId": stay_id}

        event = self._create_business_event(service_code, event_type, payload)
        self.state["pendingEvents"].append(event)
        self._save_state()
        return event

    def create_due_heartbeats(self, now: datetime, interval_seconds: float) -> int:
        if now.tzinfo is None or now.utcoffset() is None:
            raise ValueError("Heartbeat time must include a timezone.")
        if interval_seconds <= 0:
            raise ValueError("interval_seconds must be positive.")
        if self.state["pendingEvents"]:
            return 0

        created = 0
        for service_code in SERVICES:
            service = self.state["services"][service_code]
            last_heartbeat = service["lastHeartbeatAt"]
            if last_heartbeat is not None:
                previous = datetime.fromisoformat(last_heartbeat.replace("Z", "+00:00"))
                if (now - previous).total_seconds() < interval_seconds:
                    continue

            event = self._create_business_event(
                service_code,
                "HEARTBEAT",
                {},
                sequence=None,
                occurred_at=now,
            )
            service["lastHeartbeatAt"] = self._format_time(now)
            self.state["pendingEvents"].append(event)
            created += 1

        if created:
            self._save_state()
        return created

    def _new_state(self, initial_occupancy_ratio: float) -> dict[str, Any]:
        services: dict[str, dict[str, Any]] = {}
        for service_code, physical_beds in SERVICES.items():
            initial_occupancy = int(physical_beds * initial_occupancy_ratio)
            services[service_code] = {
                "openedBeds": physical_beds,
                "activeStayIds": [str(uuid.uuid4()) for _ in range(initial_occupancy)],
                "sequence": 0,
                "initialized": False,
                "lastHeartbeatAt": None,
            }
        return {
            "formatVersion": 1,
            "services": services,
            "pendingEvents": [],
        }

    def _queue_initial_states(self) -> None:
        for service_code in SERVICES:
            service = self.state["services"][service_code]
            event = self._create_business_event(
                service_code,
                "INITIAL_STATE",
                {
                    "openedBeds": service["openedBeds"],
                    "activeStayIds": list(service["activeStayIds"]),
                    "pendingRequestIds": [],
                },
            )
            service["initialized"] = True
            self.state["pendingEvents"].append(event)

    def _create_business_event(
        self,
        service_code: str,
        event_type: str,
        payload: dict[str, Any],
        sequence: int | None = None,
        occurred_at: datetime | None = None,
    ) -> dict[str, Any]:
        service = self.state["services"][service_code]
        if sequence is None and event_type != "HEARTBEAT":
            service["sequence"] += 1
            sequence = service["sequence"]

        return {
            "schemaVersion": SCHEMA_VERSION,
            "eventId": str(uuid.uuid4()),
            "traceId": str(uuid.uuid4()),
            "sourceId": f"{SOURCE_PREFIX}-{service_code}",
            "serviceCode": service_code,
            "sequence": sequence,
            "eventType": event_type,
            "occurredAt": self._format_time(occurred_at or datetime.now(timezone.utc)),
            "payload": payload,
        }

    def _load_state(self) -> dict[str, Any]:
        try:
            with self.state_path.open(encoding="utf-8") as state_file:
                state = json.load(state_file)
        except (OSError, json.JSONDecodeError) as error:
            raise ValueError(f"Could not load simulator state from {self.state_path}.") from error

        if not isinstance(state, dict) or state.get("formatVersion") != 1:
            raise ValueError(f"Unsupported or malformed simulator state in {self.state_path}.")
        services = state.get("services")
        pending_events = state.get("pendingEvents")
        if not isinstance(services, dict) or set(services) != set(SERVICES):
            raise ValueError(f"Simulator state must contain exactly {', '.join(SERVICES)}.")
        if not isinstance(pending_events, list):
            raise ValueError("Simulator state pendingEvents must be a list.")

        for service_code, physical_beds in SERVICES.items():
            service = services[service_code]
            if not isinstance(service, dict):
                raise ValueError(f"Malformed persisted state for {service_code}.")
            active_stay_ids = service.get("activeStayIds")
            opened_beds = service.get("openedBeds")
            sequence = service.get("sequence")
            if (
                opened_beds != physical_beds
                or not isinstance(active_stay_ids, list)
                or len(active_stay_ids) > opened_beds
                or not isinstance(sequence, int)
                or sequence < 1
                or service.get("initialized") is not True
            ):
                raise ValueError(f"Invalid persisted occupancy or sequence for {service_code}.")

        return state

    def _save_state(self) -> None:
        self.state_path.parent.mkdir(parents=True, exist_ok=True)
        temporary_path: Path | None = None
        try:
            with tempfile.NamedTemporaryFile(
                mode="w",
                encoding="utf-8",
                dir=self.state_path.parent,
                prefix=f"{self.state_path.name}.",
                suffix=".tmp",
                delete=False,
            ) as state_file:
                temporary_path = Path(state_file.name)
                json.dump(self.state, state_file, separators=(",", ":"), ensure_ascii=False)
                state_file.flush()
                os.fsync(state_file.fileno())
            os.replace(temporary_path, self.state_path)
        except OSError:
            if temporary_path is not None:
                temporary_path.unlink(missing_ok=True)
            raise

    @staticmethod
    def _format_time(value: datetime) -> str:
        if value.tzinfo is None or value.utcoffset() is None:
            raise ValueError("Event time must include a timezone.")
        return value.astimezone(timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z")
