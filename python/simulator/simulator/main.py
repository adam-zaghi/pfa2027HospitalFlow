import logging
import os
import random
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

from simulator.events import HospitalSimulator
from simulator.kafka_publisher import KafkaPublisher


LOGGER = logging.getLogger("hospitalflow.simulator")


@dataclass(frozen=True)
class Configuration:
    bootstrap_servers: str
    movement_interval_seconds: float
    heartbeat_interval_seconds: float
    initial_occupancy_ratio: float
    state_path: Path
    random_seed: int | None

    @classmethod
    def from_environment(cls) -> "Configuration":
        default_state_path = Path(__file__).resolve().parent.parent / ".simulator-state.json"
        bootstrap_servers = os.environ.get("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092").strip()
        movement_interval = float(os.environ.get("MOVEMENT_INTERVAL_SECONDS", "3"))
        heartbeat_interval = float(os.environ.get("HEARTBEAT_INTERVAL_SECONDS", "30"))
        occupancy_ratio = float(os.environ.get("INITIAL_OCCUPANCY_RATIO", "0.6"))
        seed_value = os.environ.get("SIMULATOR_RANDOM_SEED")
        if not bootstrap_servers:
            raise ValueError("KAFKA_BOOTSTRAP_SERVERS must not be empty.")
        if movement_interval <= 0 or heartbeat_interval <= 0:
            raise ValueError("Movement and heartbeat intervals must be positive.")
        if not 0 <= occupancy_ratio <= 1:
            raise ValueError("INITIAL_OCCUPANCY_RATIO must be between 0 and 1.")

        return cls(
            bootstrap_servers=bootstrap_servers,
            movement_interval_seconds=movement_interval,
            heartbeat_interval_seconds=heartbeat_interval,
            initial_occupancy_ratio=occupancy_ratio,
            state_path=Path(os.environ.get("SIMULATOR_STATE_PATH", str(default_state_path))),
            random_seed=int(seed_value) if seed_value is not None else None,
        )


def run(configuration: Configuration) -> None:
    simulator = HospitalSimulator(
        configuration.state_path,
        initial_occupancy_ratio=configuration.initial_occupancy_ratio,
        rng=random.Random(configuration.random_seed),
    )
    publisher = KafkaPublisher(configuration.bootstrap_servers)
    next_movement_at = time.monotonic() + configuration.movement_interval_seconds

    LOGGER.info(
        "Starting simulator topic=hospital.raw.v1 services=MED,SUR,PED state=%s",
        configuration.state_path,
    )
    try:
        while True:
            pending_events = simulator.pending_events()
            if pending_events:
                event = pending_events[0]
                try:
                    publisher.publish(event)
                    simulator.acknowledge_pending(event["eventId"])
                except Exception:
                    LOGGER.exception(
                        "Could not publish eventId=%s; it remains persisted for retry.",
                        event["eventId"],
                    )
                    time.sleep(min(configuration.movement_interval_seconds, 1.0))
                continue

            now = time.monotonic()
            simulator.create_due_heartbeats(
                datetime.now(timezone.utc),
                configuration.heartbeat_interval_seconds,
            )
            if simulator.pending_events():
                continue

            if now >= next_movement_at:
                event = simulator.create_random_movement()
                next_movement_at = now + configuration.movement_interval_seconds
                LOGGER.info(
                    "Generated eventType=%s serviceCode=%s sequence=%s eventId=%s",
                    event["eventType"],
                    event["serviceCode"],
                    event["sequence"],
                    event["eventId"],
                )
                continue

            time.sleep(min(0.25, next_movement_at - now))
    finally:
        publisher.close()


def main() -> None:
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )
    try:
        run(Configuration.from_environment())
    except KeyboardInterrupt:
        LOGGER.info("Simulator stopped.")
    except (ValueError, OSError) as error:
        LOGGER.error("Simulator configuration or state error: %s", error)
        raise


if __name__ == "__main__":
    main()
