import json
import unittest
from summarize import summarize


def event(duration, outcome=1, message="imageshare.image.decode", category=1):
    return json.dumps({"event_type": "LogRecord", "fields": {
        "rendered_message": message, "category": category,
        "outcome": outcome, "duration_ns": duration * 1_000_000,
    }})


class SummaryTests(unittest.TestCase):
    def test_separates_failures_and_cancellation_from_latency_percentiles(self):
        result = summarize([event(10), event(30), event(200, 2), event(500, 3)])
        self.assertEqual({"success": 2, "failure": 1, "cancelled": 1,
                          "p50_ms": 10, "p95_ms": 30, "max_ms": 30},
                         result["imageshare.image.decode"])

    def test_excludes_instantaneous_and_non_performance_records(self):
        self.assertEqual({}, summarize([event(0, 0), event(25, category=0),
                                        event(20, message="other.event")]))

    def test_groups_varying_dimensions_without_exposing_them(self):
        result = summarize([event(10, message="imageshare.image width=800"),
                            event(20, message="imageshare.image width=1600")])
        self.assertEqual(["imageshare.image"], list(result))
        self.assertEqual(2, result["imageshare.image"]["success"])

    def test_rejects_malformed_input(self):
        with self.assertRaises(ValueError):
            summarize(["not-json"])


if __name__ == "__main__":
    unittest.main()
