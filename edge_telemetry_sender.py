#!/usr/bin/env python3
"""Send flood telemetry alerts to the Spring Boot backend."""

import argparse
import json
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


DEFAULT_ENDPOINT = "http://localhost:8080/api/v1/telemetry/alerts"


def send_alert(endpoint, alert):
    payload = json.dumps(alert).encode("utf-8")
    request = Request(
        endpoint,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urlopen(request, timeout=10) as response:
        body = response.read().decode("utf-8")
        return response.status, json.loads(body) if body else {}


def simulated_alert(index):
    severities = ("LOW", "MEDIUM", "HIGH", "CRITICAL")
    return {
        "zoneId": f"drone-zone-{index:02d}",
        "severity": severities[(index - 1) % len(severities)],
        "waterLevelCm": 74.5 + index * 3.25,
        "latitude": 27.7172,
        "longitude": 85.3240,
        "packetLossRate": 0.02,
        "protocol": "UDP",
    }


def load_payload(source):
    try:
        if source == "-":
            payload_text = sys.stdin.read()
        else:
            with open(source, encoding="utf-8") as payload_file:
                payload_text = payload_file.read()
        payload = json.loads(payload_text)
    except (OSError, json.JSONDecodeError) as error:
        raise ValueError(f"Could not read a valid JSON payload: {error}") from error

    if not isinstance(payload, dict):
        raise ValueError("The telemetry payload must be a JSON object")
    return payload


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", default=DEFAULT_ENDPOINT, help="Alert ingestion endpoint")
    payload_source = parser.add_mutually_exclusive_group(required=True)
    payload_source.add_argument(
        "--simulate",
        action="store_true",
        help="Send generated sample alerts for each severity",
    )
    payload_source.add_argument(
        "--payload",
        metavar="FILE",
        help="Send a real telemetry JSON object from FILE, or '-' to read it from stdin",
    )
    parser.add_argument("--count", type=int, default=4, help="Number of simulated alerts to send")
    parser.add_argument("--interval", type=float, default=0.0, help="Delay between simulated alerts in seconds")
    args = parser.parse_args()

    if args.simulate and args.count < 1:
        parser.error("--count must be at least 1")
    if args.simulate and args.interval < 0:
        parser.error("--interval cannot be negative")

    try:
        if args.payload is not None:
            status, response = send_alert(args.url, load_payload(args.payload))
            print(f"HTTP {status}: {json.dumps(response)}")
            return 0

        for index in range(1, args.count + 1):
            status, response = send_alert(args.url, simulated_alert(index))
            print(f"HTTP {status}: {json.dumps(response)}")
            if index < args.count:
                time.sleep(args.interval)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    except HTTPError as error:
        body = error.read().decode("utf-8", errors="replace")
        print(f"Backend returned HTTP {error.code}: {body}", file=sys.stderr)
        return 1
    except URLError as error:
        print(f"Could not reach telemetry backend: {error.reason}", file=sys.stderr)
        return 1
    except (TimeoutError, json.JSONDecodeError) as error:
        print(f"Telemetry request failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
