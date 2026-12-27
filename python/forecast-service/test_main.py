import importlib.util
import pathlib
import unittest


MODULE_PATH = pathlib.Path(__file__).with_name("main.py")
SPEC = importlib.util.spec_from_file_location("forecast_worker", MODULE_PATH)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class PersistenceForecastTest(unittest.TestCase):
    def test_four_horizons_keep_the_observed_occupancy(self):
        result = MODULE.create_submission("MED", 26, "2026-12-27T12:00:00Z")
        self.assertEqual(result["modelVersion"], "persistence-v1")
        self.assertEqual([item["horizonMinutes"] for item in result["estimates"]], [15, 30, 45, 60])
        self.assertEqual([item["occupiedBeds"] for item in result["estimates"]], [26, 26, 26, 26])
        self.assertEqual(result, MODULE.create_submission("MED", 26, "2026-12-27T12:00:00Z"))
        self.assertNotEqual(result["inferenceRunId"],
                            MODULE.create_submission("SUR", 26, "2026-12-27T12:00:00Z")["inferenceRunId"])


if __name__ == "__main__":
    unittest.main()
