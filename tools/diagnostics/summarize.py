"""Summarize JSON lines from Tracebox's `tbdiag decode`; never opens raw artifacts."""
import argparse
import json
import math
import sys
from collections import Counter, defaultdict


def summarize(lines):
    durations = defaultdict(list)
    outcomes = defaultdict(Counter)
    for number, line in enumerate(lines, 1):
        if not line.strip():
            continue
        if number > 100_000 or len(line) > 64 * 1024:
            raise ValueError("Input exceeds the bounded report size")
        record = json.loads(line)
        if record.get("event_type") != "LogRecord":
            continue
        fields = record.get("fields", {})
        message = fields.get("rendered_message", "")
        if not message.startswith("imageshare.") or fields.get("category") != 1:
            continue
        # Numeric details do not fragment a metric into separate groups. Stage is static text.
        metric = message.split()[0]
        outcome = fields.get("outcome", 0)
        if outcome not in (1, 2, 3):  # instantaneous observations are not durations
            continue
        duration = fields.get("duration_ns", 0)
        if not isinstance(duration, (int, float)) or duration < 0 or not math.isfinite(duration):
            raise ValueError("Invalid duration")
        outcomes[metric][{1: "success", 2: "failure", 3: "cancelled"}[outcome]] += 1
        if outcome == 1:
            durations[metric].append(duration / 1_000_000)
    result = {}
    for metric, counts in sorted(outcomes.items()):
        values = sorted(durations[metric])
        result[metric] = dict(counts)
        if values:
            for label, fraction in (("p50_ms", .5), ("p95_ms", .95), ("max_ms", 1)):
                result[metric][label] = round(values[math.ceil(len(values) * fraction) - 1], 3)
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("decoded_jsonl", help="Output of tbdiag decode ARCHIVE")
    args = parser.parse_args()
    try:
        with open(args.decoded_jsonl, encoding="utf-8-sig") as source:
            print(json.dumps(summarize(source), indent=2))
    except (ValueError, OSError) as error:
        # Do not echo the input record, which may include diagnostic evidence.
        sys.exit(f"Unable to summarize diagnostics: {type(error).__name__}")
