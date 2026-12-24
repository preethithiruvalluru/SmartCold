# SmartCold

**AI-powered IoT and cloud-based cold chain monitoring with automated temperature control, predictive spoilage detection and an AI chatbot.**

SmartCold watches the temperature and humidity of vaccines, medicine, dairy products, fruit, fish, meat and frozen food in cold rooms and trucks. An ESP32 board switches the cooling by itself, also without internet. A website shows live values, alerts, routes, reports and spoilage risks, and a chatbot answers questions about them.

> **College project for demonstration.** The sample data and the simulated devices are marked as such. The prediction model learned from simulated data and cannot decide whether food or medicine is safe. The system is not certified for real use.

## What it can do

- Automatic cooling on the device: switching points with a gap, rest times, manual mode, safe mode when the sensor fails
- Works without internet: readings are stored on the device and uploaded later, without gaps or duplicates
- Live dashboard, temperature and humidity graphs, GPS route on a map
- Alerts for temperature, humidity, door, power, sensor, cooling and offline devices, also by email
- Spoilage risk (Low, Medium, High) with reasons
- Predictive maintenance: finds cooling units that get weaker
- Chatbot with three modes. It can only read, and never controls the cooling
- Reports as PDF and CSV
- Three roles: Admin, Warehouse Manager, Transport Manager

## How it works

![System architecture](documentation/diagrams/architecture.svg)

| Part | Technology | Folder |
|---|---|---|
| Device | ESP32 (C++), or a simulator in Python | `iot` |
| Messages | MQTT with Mosquitto | `iot/broker` |
| Backend | Java 21, Spring Boot 4, Spring Security (JWT) | `backend` |
| Database | MySQL 8 | `database` |
| Predictions | Python, scikit-learn, FastAPI | `ml-model` |
| Chatbot | Claude API, called only by the backend | `backend/.../chatbot` |
| Website | React 19, Vite, Bootstrap, Recharts, Leaflet | `frontend` |
| Online version | Render and Vercel, or your own server with Docker Compose and Caddy (HTTPS) | `render.yaml`, `deployment` |

## Start it on a Windows computer

You need Java 21 or newer, Maven, Node.js 22.12 or newer, Python 3.13, MySQL 8 and [Mosquitto](https://mosquitto.org/download/). Details: [setup.md](documentation/setup.md).

1. `database\setup_database.cmd`, then `database\create_app_user.cmd`. Keep the password that it shows.
2. `iot\setup_iot.cmd` creates the passwords of the devices.
3. `start_all.cmd` opens the broker, prediction service, backend, website and simulator. Type the database password in the backend window. The first time you also choose a password for the sample users.
4. Open <http://localhost:5173> and log in as `admin@smartcold.example`.

No hardware is needed: the simulator pretends to be four ESP32 boards. Type `help` in its window to open doors or break sensors.

For AI answers of the chatbot: `ant auth login`, or set `ANTHROPIC_API_KEY`. The `ant` CLI: <https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart>. Without it, the chatbot shows a list of live values.

## Put it online for free

Website on Vercel, backend on Render, database on TiDB Cloud. Your computer can be switched off.

1. `deployment\setup_cloud_database.cmd` creates the tables in the cloud database, with sample data or a copy of your data.
2. Render: **New > Blueprint**, choose this repository. The file `render.yaml` describes both services.
3. Vercel: root directory `frontend`, environment variable `VITE_API_URL` = address of the backend. Then deploy again.

All steps for beginners: [deploy-render-vercel.md](documentation/deploy-render-vercel.md).

## Start it on your own server

```
cd deployment
python3 create_env.py your-domain.example
sudo docker compose --profile demo up -d --build
```

All steps: [phase8-deployment.md](documentation/phase8-deployment.md).

## Guides

| Phase | Guide |
|---|---|
| 1 Planning | [architecture.md](documentation/architecture.md) |
| 2 Database | [phase2-database.md](documentation/phase2-database.md) |
| 3 Backend | [phase3-backend.md](documentation/phase3-backend.md), [api_documentation.md](documentation/api_documentation.md) |
| 4 Website | [phase4-frontend.md](documentation/phase4-frontend.md) |
| 5 IoT | [phase5-iot.md](documentation/phase5-iot.md) |
| 6 Predictions | [phase6-ml.md](documentation/phase6-ml.md) |
| 7 Chatbot | [phase7-chatbot.md](documentation/phase7-chatbot.md) |
| 8 Tests and online version | [phase8-deployment.md](documentation/phase8-deployment.md), [deploy-render-vercel.md](documentation/deploy-render-vercel.md) |

## Safety

Use only low voltage (USB and 12 V DC). Never connect mains voltage, a refrigerator or a compressor to the relay of this project. See [phase5-iot.md](documentation/phase5-iot.md).
