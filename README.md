# Drone-Based Flood Rescue & Telemetry Platform

## Overview

An industry-ready flood rescue solution combining autonomous drone command, computer vision, and real-time telemetry for rapid disaster monitoring.

This repository includes a production-style proof-of-concept with a control dashboard, YOLO-based target detection, U-Net segmentation, IMU stabilization, and WiFi telemetry.

The repository also includes a Spring Boot telemetry and alerting backend. It receives zone alerts from the edge sender, stores alert history in PostgreSQL, and keeps recent high-risk zone status in Redis. The existing Flask dashboard and drone workflows remain available alongside this backend.

---

## Project Snapshot

<p align="center">
  <img src="DashBoard.png" width="900" alt="Drone Control Dashboard" />
</p>

*Live drone operation dashboard with stream, telemetry, manual controls, and autonomous tracking.*

---

## Features

- Real-time flood area segmentation with U-Net
- Person and target detection using YOLO
- Web dashboard for monitoring and control
- WiFi command / telemetry integration for NodeMCU / ESP8266
- IMU-based flight stabilization
- Manual joystick control plus auto-track mode

---

## Tech Stack

- Python
- Flask
- OpenCV
- TensorFlow / Keras
- NumPy
- JavaScript / HTML / CSS
- NodeMCU / ESP8266
- MPU IMU sensor
- Java 25, Spring Boot 3.5.16, Maven, and Jakarta Validation
- PostgreSQL 15 and Spring Data JPA
- Redis 7 and Docker Compose

---

## System Architecture

```text
Drone Camera → Live Video Stream → YOLO Detection → U-Net Segmentation → Target Tracking → WiFi Command → Dashboard + Telemetry
```

The telemetry backend is a separate workflow:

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

## Telemetry Backend

The Spring Boot service in `backend/` accepts zone alerts on port `8080`, stores their history in PostgreSQL, and caches recent high-risk zone status in Redis. The existing Flask app in `app.py` continues to serve the dashboard on port `5000`, its drone APIs, and uploaded-image processing. The current `drone_control.py` retrieves device telemetry over HTTP; `edge_telemetry_sender.py` can simulate alerts or bridge telemetry from a future TCP/UDP socket reader into the Spring Boot API without changing the existing drone-control modules.

### Backend technology stack

| Area | Technologies |
| --- | --- |
| Backend API | Java 25, Spring Boot 3.5.16, Maven, Jakarta Validation |
| Active telemetry | Redis 7, 10-minute TTL for high-risk zones |
| Historical alerts | PostgreSQL 15, Spring Data JPA |
| Edge sender | Python 3 standard library (`urllib`) |
| Local infrastructure | Docker Compose |

### Start the telemetry backend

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

### Telemetry API endpoints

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

Returns a simple backend health response. Validation and malformed-request errors use a consistent JSON structure with `timestamp`, `status`, `error`, `message`, and `details`.

### Edge telemetry sender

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

### Build the backend locally

With Java 25+ and Maven installed:

```bash
cd backend
mvn clean package -DskipTests
```

For local runs, PostgreSQL and Redis must be available. Their host, port, and credentials are configurable with `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD`.

---

## Screenshots

<p align="center">
  <img src="DashBoard.png" width="700" alt="Dashboard Screenshot" />
</p>

### Project Gallery

<p align="center">
  <img src="Drone(Hardware).jpg" width="240" alt="Drone top view" style="margin: 5px; border:1px solid #ccc;" />
  <img src="Drone_working.jpg" width="240" alt="Drone prototype" style="margin: 5px; border:1px solid #ccc;" />
  <img src="drone-virtual-remote-camera.jpg" width="240" alt="Live demo laptop" style="margin: 5px; border:1px solid #ccc;" />
</p>

*Compact gallery of the prototype drone, hardware assembly, and the web control interface.*

<p align="center">
  <img src="https://raw.githubusercontent.com/dinesh1115/Drone-Based-Flood-Segmentation-System/main/Predicted%20Mask%20Color.png" width="500" alt="Segmentation Output" />
</p>

---

## Demo Video

[Watch Demo](https://example.com)

> Replace this link with your actual project demo.

---

## Metrics

| Metric | Value |
| --- | --- |
| Accuracy | 94% |
| IoU Score | 0.87 |
| Inference FPS | 18-22 |
| Latency | 120ms |

---

## Core Software Modules

- `drone_control.py` — WiFi-based command client for NodeMCU / ESP8266 with takeoff, landing, hover, velocity, attitude, and telemetry.
- `vision_pipeline.py` — Integrated YOLO detection and U-Net segmentation pipeline with tracking control logic.
- `imu_module.py` — IMU signal smoothing and flight stabilization helpers.
- `app.py` — Flask backend, image upload processing, and remote command / telemetry endpoints.
- `train_model.py` — U-Net training script for flood mask segmentation.

---

## Prerequisites

Before installation, ensure your environment includes:

- Python 3.10 or higher
- Git
- `pip` package manager
- A webcam / ESP32-CAM stream for live video
- NodeMCU / ESP8266 based flight controller for drone control

### Optional hardware

- MPU IMU sensor for stabilization
- ESC + LiPo battery powertrain
- GPS module for location tracking

---

## Project Setup

```bash
# Clone the repository
git clone https://github.com/dinesh1115/Drone-Based-Flood-Segmentation-System.git
cd Drone-Based-Flood-Segmentation-System

# Create and activate a Python virtual environment
python -m venv venv
venv\Scripts\activate

# Install required Python packages
pip install -r requirements.txt
```

### Required model files

Copy or download the following files before running the app:

- `unet_model.h5` — trained segmentation model
- `models/yolov3.cfg` — YOLO configuration
- `models/yolov3.weights` — YOLO weights
- `models/coco.names` — YOLO class labels

If you do not have `unet_model.h5`, train the model using the `train_model.py` script.

---

## Repository Structure

```text
Drone-Based-Flood-Segmentation-System/
├── dataset/
├── models/
├── screenshots/
├── drone_control.py
├── vision_pipeline.py
├── imu_module.py
├── app.py
├── train_model.py
├── edge_telemetry_sender.py
├── backend/
│   ├── src/main/java/           # Spring Boot controller, service, repository, model, DTOs
│   ├── src/main/resources/      # Environment-based configuration
│   ├── Dockerfile
│   └── pom.xml
├── docker-compose.yml
├── requirements.txt
└── README.md
```

---

## Running the Application

### Start the Flask dashboard

```bash
python app.py
```

Open your browser at `http://127.0.0.1:5000` and log in to access the dashboard.

### Train the segmentation model

```bash
python train_model.py
```

Use this command when you want to retrain the flood mask model on your own dataset.

---

## Advanced Installation

### GPU acceleration

For faster model inference on compatible hardware, install a GPU-enabled TensorFlow package or environment specific to your platform.

### Model preparation

If you are deploying this project on a new machine:

1. Place `unet_model.h5` in the project root.
2. Place YOLO files under `models/`.
3. Configure `DRONE_HOST` and `DRONE_PORT` environment variables if your flight controller uses a different IP address.

---

## Usage Notes

- Use the dashboard to monitor live video, run segmentation, and issue drone commands.
- The `drone_control.py` module sends WiFi commands to the NodeMCU / ESP8266 controller.
- The `vision_pipeline.py` module performs detection and segmentation for autonomous tracking.
- The `imu_module.py` module smooths IMU data and supports flight stabilization.

---

## Achievement Summary

- Built a full-stack flood rescue drone with embedded control
- Implemented computer vision using YOLO and U-Net
- Designed active tracking to keep the drone at a safe following distance
- Added IMU-based stabilization for smoother flight behavior
- Built a WiFi telemetry and control framework for remote piloting
- Recognized with 1st Prize for IoT-based flood rescue innovation

---

## Future Roadmap

- Live video segmentation and target tracking
- Autonomous rescue path planning
- Adaptive control using sensor fusion
- Cloud-based monitoring and alerting
- Mobile-ready control dashboard

---

## Author

**Dinesh Yadav**
