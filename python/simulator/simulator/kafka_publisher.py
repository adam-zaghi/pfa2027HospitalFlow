import json
import logging
from typing import Any


LOGGER = logging.getLogger(__name__)
TOPIC = "hospital.raw.v1"


class KafkaPublisher:
    def __init__(self, bootstrap_servers: str, client_id: str = "hospitalflow-simulator") -> None:
        from confluent_kafka import Producer

        self.producer = Producer(
            {
                "bootstrap.servers": bootstrap_servers,
                "client.id": client_id,
                "acks": "all",
                "enable.idempotence": True,
            }
        )

    def publish(self, event: dict[str, Any], timeout_seconds: float = 10.0) -> None:
        encoded_event = json.dumps(event, separators=(",", ":"), ensure_ascii=False)
        delivery: list[tuple[Any, Any]] = []

        def on_delivery(error: Any, message: Any) -> None:
            delivery.append((error, message))

        self.producer.produce(
            TOPIC,
            key=event["serviceCode"],
            value=encoded_event,
            on_delivery=on_delivery,
        )
        remaining = self.producer.flush(timeout_seconds)
        if remaining:
            raise TimeoutError(f"Kafka did not acknowledge event {event['eventId']} before timeout.")
        if not delivery:
            raise RuntimeError(f"Kafka returned no delivery report for event {event['eventId']}.")
        error, message = delivery[0]
        if error is not None:
            raise RuntimeError(f"Kafka rejected event {event['eventId']}: {error}")

        LOGGER.info(
            "Published topic=%s key=%s partition=%s offset=%s event=%s",
            TOPIC,
            event["serviceCode"],
            message.partition(),
            message.offset(),
            encoded_event,
        )

    def close(self, timeout_seconds: float = 10.0) -> None:
        remaining = self.producer.flush(timeout_seconds)
        if remaining:
            LOGGER.error("Kafka shutdown left %s message(s) undelivered.", remaining)
