"""Refuse to publish when simulator state does not match activity state."""
import json
import os
import time
from pathlib import Path
from urllib.error import URLError
from urllib.request import urlopen


def check_alignment(path, services):
    if not path.exists():
        return len(services) == 0
    saved = json.loads(path.read_text(encoding="utf-8"))
    if saved.get("pendingEvents"):
        return False
    current = {row["serviceCode"]: row for row in services}
    if set(current) != {"MED", "SUR", "PED"}:
        return False
    for code, row in current.items():
        source = saved["services"][code]
        if row["lastSequence"] != source["sequence"] or row["occupiedBeds"] != len(source["activeStayIds"]):
            return False
    return True


def main():
    path = Path(os.environ["SIMULATOR_STATE_PATH"])
    url = os.environ.get("ACTIVITY_SERVICE_URL", "http://activity-service:8084") + "/api/dashboard"
    for attempt in range(60):
        try:
            with urlopen(url, timeout=3) as response:
                services = json.load(response)["services"]
            if not check_alignment(path, services):
                raise SystemExit("Simulator state differs from activity; reconcile before starting.")
            os.execvp("python", ["python", "-m", "simulator.main"])
        except (URLError, TimeoutError, ConnectionError):
            if attempt == 59:
                raise SystemExit("Activity service unavailable; simulator not started.")
            time.sleep(2)


if __name__ == "__main__":
    main()
