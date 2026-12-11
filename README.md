# Real-Time Flood Telemetry & Alerting System

This repository contains two related backend workflows:

- The **Spring Boot Telemetry & Alerting Backend** in `backend/` accepts zone alerts on port `8080`, stores their history in PostgreSQL, and caches recent high-risk zone status in Redis.
- The **existing Flask / edge workflow** in `app.py` serves the drone dashboard on port `5000`, exposes its existing drone APIs, and processes uploaded images. The separate `edge_telemetry_sender.py` bridges edge telemetry into the Spring Boot API.

The existing Flask dashboard, drone-control code, IMU helpers, and computer-vision pipeline remain in place. The current `drone_control.py` retrieves device telemetry over HTTP; the optional sender can be called from a future TCP/UDP socket reader or another edge pipeline without changing those existing modules.

## Architecture

```text
Edge Stream / Python Sender
          |
          | JSON POST /api/v1/telemetry/alerts
          v
Spring Boot REST API
          |
          +----> Redis Active Zone Cache (10-minute TTL)
          |
          +----> PostgreSQL Historical Storage

Existing Flask / drone / image workflow (app.py) ---> Dashboard and legacy APIs
```

## Tech stack

| Area | Technologies |
| --- | --- |
| Backend API | Java 25, Spring Boot 3.5.16, Maven, Jakarta Validation |
| Active telemetry | Redis 7, 10-minute TTL for high-risk zones |
| Historical alerts | PostgreSQL 15, Spring Data JPA |
| Edge sender | Python 3 standard library (`urllib`) |
| Existing drone application | Flask, OpenCV, TensorFlow/Keras, NumPy |
| Local infrastructure | Docker Compose |

## Quick start: telemetry backend

Install Docker Desktop or Docker Engine with the Compose plugin, then run from the repository root:

```bash
docker compose up --build
```

This starts PostgreSQL, Redis, and the backend at `http://localhost:8080`. PostgreSQL data is persisted in the `postgres_data` volume. The values below are local-development defaults; override credentials before deploying outside a local environment.

| Variable | Default | Used by |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Spring Boot server |
| `DB_HOST` | `localhost` (Compose sets `postgres`) | PostgreSQL host |
| `DB_PORT` | `5432` | PostgreSQL port |
| `DB_NAME` | `flood_telemetry` | Database name |
| `DB_USERNAME` | `flood_user` | Database user |
| `DB_PASSWORD` | `flood_password` | Database password |
| `REDIS_HOST` | `localhost` (Compose sets `redis`) | Redis host |
| `REDIS_PORT` | `6379` | Redis port |
| `REDIS_PASSWORD` | empty | Optional Redis password |
| `DRONE_HOST` | `192.168.4.1` | Existing Flask drone controller |
| `DRONE_PORT` | `80` | Existing Flask drone controller |

For example, set Compose overrides in PowerShell before starting:

```powershell
$env:DB_PASSWORD = "choose-a-local-password"
$env:REDIS_PASSWORD = "choose-a-redis-password"
docker compose up --build
```

Check backend readiness:

```bash
curl http://localhost:8080/api/v1/telemetry/health
```

Expected response:

```json
{"status":"UP"}
```

### API endpoints

#### `POST /api/v1/telemetry/alerts`

Submits an alert. `packetLossRate` is a fraction from `0` to `1`; coordinates must be valid latitude/longitude values. High and critical alerts update the Redis active-zone cache.

```bash
curl -X POST http://localhost:8080/api/v1/telemetry/alerts \
  -H "Content-Type: application/json" \
  -d '{
    "zoneId": "river-sector-7",
    "severity": "CRITICAL",
    "waterLevelCm": 184.5,
    "latitude": 27.7172,
    "longitude": 85.3240,
    "packetLossRate": 0.02,
    "protocol": "UDP"
  }'
```

Returns `201 Created` with the stored alert, generated UUID, and timestamp. Severity must be `LOW`, `MEDIUM`, `HIGH`, or `CRITICAL`; protocol must be `UDP` or `TCP`.

#### `GET /api/v1/telemetry/zones/active`

Returns active high-risk zones from Redis. If the cache is empty, the service falls back to recent high-risk records in PostgreSQL.

```bash
curl http://localhost:8080/api/v1/telemetry/zones/active
```

#### `GET /api/v1/telemetry/zones/{zoneId}/history`

Returns alerts for the specified zone, newest first.

```bash
curl http://localhost:8080/api/v1/telemetry/zones/river-sector-7/history
```

#### `GET /api/v1/telemetry/health`

Returns a simple backend health response.

Validation and malformed-request errors use a consistent JSON structure with `timestamp`, `status`, `error`, `message`, and `details`.

### Edge sender simulation

With the backend running, use Python 3 to send generated alerts:

```bash
python edge_telemetry_sender.py --simulate
```

By default, this sends one alert for each severity (`LOW`, `MEDIUM`, `HIGH`, and `CRITICAL`) immediately. Use `--count` to send a different number of generated alerts, or `--interval` to add a delay.

To send a real payload already captured by an edge process, provide a JSON file or pipe one through standard input:

```bash
python edge_telemetry_sender.py --payload alert.json
echo '{"zoneId":"river-sector-7","severity":"HIGH","waterLevelCm":140.0,"latitude":27.7172,"longitude":85.3240,"packetLossRate":0.02,"protocol":"UDP"}' | python edge_telemetry_sender.py --payload -
```

An edge receiver can also import `send_alert` and pass a decoded JSON object directly:

```python
from edge_telemetry_sender import DEFAULT_ENDPOINT, send_alert

status, response = send_alert(DEFAULT_ENDPOINT, alert_payload)
```

Each payload must follow the fields and validation rules shown in the POST example above. Override the destination with `--url` if the backend is not on localhost.

## Existing drone and segmentation application

### Python setup

Use Python 3.10 or later:

```powershell
python -m venv venv
venv\Scripts\activate
pip install -r requirements.txt
```

Before starting the existing Flask dashboard, provide the model assets expected by the repository:

- `unet_model.h5` in the project root.
- `models/yolov3.cfg`, `models/yolov3.weights`, and `models/coco.names` for YOLO-based detection.

Run the existing dashboard with:

```bash
python app.py
```

The dashboard is available at `http://127.0.0.1:5000`. Configure the flight-controller address with `DRONE_HOST` and `DRONE_PORT` as needed.

## Build backend locally

With Java 25+ and Maven installed:

```bash
cd backend
mvn clean package -DskipTests
```

For local runs, PostgreSQL and Redis must be available. Their host, port, and credentials are configurable with `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD`.

## Repository layout

```text
.
├── backend/                     # Spring Boot REST API
│   ├── src/main/java/           # controller, service, repository, model, DTOs
│   ├── src/main/resources/      # environment-based configuration
│   ├── Dockerfile
│   └── pom.xml
├── app.py                       # Existing Flask dashboard and APIs
├── drone_control.py             # Existing Wi-Fi flight controller client
├── edge_telemetry_sender.py     # Optional backend ingestion sender/simulator
├── imu_module.py                # Existing IMU processing helpers
├── vision_pipeline.py           # Existing detection and segmentation pipeline
├── docker-compose.yml           # PostgreSQL, Redis, telemetry backend
└── requirements.txt
```
