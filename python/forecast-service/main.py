"""MVP forecast worker: persistence of the latest observed occupancy."""

import argparse
import json
import logging
import os
import time
import uuid
from datetime import datetime, timezone
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


SERVICE_CODES = ("MED", "SUR", "PED")
HORIZONS = (15, 30, 45, 60)
MODEL_VERSION = "persistence-v1"
LOGGER = logging.getLogger("hospitalflow.forecast")


def request_json(url: str, method: str = "GET", payload: dict | None = None) -> dict:
    headers = {"Accept": "application/json"}
    token = os.environ.get("FORECAST_INTERNAL_TOKEN", "")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    body = None
    if payload is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(payload).encode("utf-8")
    request = Request(url, data=body, headers=headers, method=method)
    with urlopen(request, timeout=5) as response:
        return json.load(response)


def create_submission(code: str, occupied_beds: int, as_of: str) -> dict:
    if occupied_beds < 0:
        raise ValueError("occupiedBeds must be nonnegative")
    run_id = uuid.uuid5(uuid.NAMESPACE_URL, f"{code}:{MODEL_VERSION}:{as_of}")
    return {
        "asOf": as_of,
        "modelVersion": MODEL_VERSION,
        "inferenceRunId": str(run_id),
        "estimates": [
            {"horizonMinutes": horizon, "occupiedBeds": occupied_beds}
            for horizon in HORIZONS
        ],
    }


def forecast_service(base_url: str, code: str) -> bool:
    state = request_json(f"{base_url}/api/dashboard/services/{code}/state")
    if state["freshness"] != "CURRENT":
        LOGGER.info("Skipping %s: activity data is stale", code)
        return False
    as_of = datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
    submission = create_submission(code, state["occupiedBeds"], as_of)
    result = request_json(f"{base_url}/internal/v1/services/{code}/forecasts", "POST", submission)
    LOGGER.info("Forecast %s: %s beds at each horizon, id=%s", code, state["occupiedBeds"], result["forecastId"])
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description="HospitalFlow persistence forecast worker")
    parser.add_argument("--once", action="store_true", help="Run one cycle and stop")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    base_url = os.environ.get("ACTIVITY_SERVICE_URL", "http://localhost:8084").rstrip("/")
    last_success = {code: 0.0 for code in SERVICE_CODES}
    while True:
        successful = 0
        for code in SERVICE_CODES:
            if not args.once and time.monotonic() - last_success[code] < 900:
                continue
            try:
                if forecast_service(base_url, code):
                    last_success[code] = time.monotonic()
                    successful += 1
            except (HTTPError, URLError, KeyError, ValueError, TimeoutError) as error:
                LOGGER.warning("Forecast %s unavailable: %s", code, error)
        if args.once:
            return 0 if successful == len(SERVICE_CODES) else 1
        time.sleep(10)


if __name__ == "__main__":
    raise SystemExit(main())
