import json
import tempfile
import unittest
from pathlib import Path

from check_state import check_alignment


class AlignmentTest(unittest.TestCase):
    def test_new_simulator_requires_empty_database(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "state.json"
            self.assertTrue(check_alignment(path, []))
            self.assertFalse(check_alignment(path, [{"serviceCode": "MED"}]))

    def test_existing_state_must_match_and_have_no_pending_events(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "state.json"
            codes = ("MED", "SUR", "PED")
            state = {"services": {code: {"sequence": 4, "activeStayIds": ["stay"]} for code in codes}, "pendingEvents": []}
            rows = [{"serviceCode": code, "lastSequence": 4, "occupiedBeds": 1} for code in codes]
            path.write_text(json.dumps(state), encoding="utf-8")
            self.assertTrue(check_alignment(path, rows))
            rows[0]["lastSequence"] = 3
            self.assertFalse(check_alignment(path, rows))
            rows[0]["lastSequence"] = 4
            state["pendingEvents"] = [{"eventId": "pending"}]
            path.write_text(json.dumps(state), encoding="utf-8")
            self.assertFalse(check_alignment(path, rows))
