# SmartCold: Phase 1, Planning and Architecture

**Objective:** agree on what we are building, which tools we use and how the parts talk to each other, before writing any code.

## 1. The idea in one paragraph

A small computer (ESP32) sits inside the cold box. It measures temperature and humidity and switches cooling on and off **by itself**. It also sends each reading over Wi-Fi to a server. The server saves the readings, raises alerts, asks a machine learning model how risky the situation is, and shows everything on a website. A chatbot on that website answers questions using the saved data.

## 2. System architecture

![System architecture](diagrams/architecture.svg)

| Part | Its job | Simple comparison |
|---|---|---|
| Sensors | Measure temperature, humidity, door and location | Eyes and nose |
| ESP32 | Controls cooling, sounds the buzzer, sends data | Local guard |
| MQTT broker | Passes messages between devices and server | Post office |
| Spring Boot backend | Checks, saves, secures and serves all data | Manager |
| MySQL | Stores everything | Record register |
| ML service | Estimates spoilage risk | Analyst |
| Claude API | Turns data into a readable answer | Spokesperson |
| React dashboard | What users see and click | Control room |
| Simulator | A Python program that pretends to be an ESP32 | Practice dummy |

## 3. How the parts talk

| From → To | Method | What travels |
|---|---|---|
| Sensors → ESP32 | Wires (1-Wire, digital pins) | Raw measurements |
| ESP32 ↔ Broker | MQTT over Wi-Fi (encrypted in the cloud) | Readings up, settings down |
| Broker ↔ Backend | MQTT | The same messages |
| Backend ↔ MySQL | JDBC | Save and read records |
| React ↔ Backend | REST API (JSON) with a login token | Pages, charts, actions |
| Backend ↔ ML service | HTTP on the same machine | Features in, risk score out |
| Backend ↔ Claude API | HTTPS | Question and verified data in, answer out |
| Backend → User | Email (SMTP) | Alerts |

The dashboard asks the backend for new data every 5 seconds. Temperature changes slowly, so this looks live and is much easier than WebSockets.

### MQTT topics

| Topic | Direction | Purpose |
|---|---|---|
| `smartcold/{deviceId}/telemetry` | device → server | Regular readings |
| `smartcold/{deviceId}/event` | device → server | Cooling ON/OFF, alarms |
| `smartcold/{deviceId}/status` | device → server | Online or offline |
| `smartcold/{deviceId}/config` | server → device | Temperature limits |
| `smartcold/{deviceId}/config/ack` | device → server | "I applied the new limits" |
| `smartcold/{deviceId}/command` | server → device | Manual cooling request |

One reading looks like this:

```json
{
  "messageId": "SIM-001-0123",
  "deviceId": "SIM-001",
  "source": "SIMULATED",
  "recordedAt": "2026-12-23T10:15:00Z",
  "temperatureC": 5.4,
  "humidityPct": 62.0,
  "doorOpen": false,
  "coolingOn": true,
  "mode": "AUTO",
  "mainsPower": true,
  "sensorOk": true
}
```

`source` is `SIMULATED` or `HARDWARE` (seeded test rows use `SAMPLE`), and the dashboard shows which one. GPS fields are added when a location is available.

## 4. Data flow

![Data flow diagram](diagrams/dataflow.svg)

**Normal monitoring.** ESP32 reads sensors → decides cooling → publishes → backend checks and saves → dashboard shows it.

**Alert.** A reading breaks a limit → backend opens **one** alert for that problem → sends one email → closes or updates it later. Without this rule you would get an email every 5 seconds.

**Changing limits.** Admin saves new limits → backend checks them → publishes to `config` → ESP32 checks them again, saves them and replies on `config/ack`.

**Internet failure.** ESP32 keeps controlling the cooling → stores readings in its own memory → uploads them after reconnecting → the backend ignores any `messageId` it already has. The server notices a missing device and marks it offline.

**Spoilage prediction.** Every few minutes the backend summarizes recent readings (time outside range, highest value, swings, humidity, product type, storage time) → ML service returns Low, Medium or High with reasons → saved and shown.

**Chatbot.** User asks → React sends it with the login token → backend finds who the user is → Claude requests data through **read-only tools** (current readings, shipments, alerts, prediction, report summary) → backend runs each query with that user's permissions → Claude writes the answer → saved to chat history.

The chatbot has **no tool that changes anything**, so it cannot switch hardware even if someone tricks it. Modes: General, Monitoring and Emergency (starts from the open critical alerts and answers in short steps).

## 5. Automatic temperature control

All of this runs **on the ESP32**, so it works without internet.

Demonstration values (illustrative only, not storage advice for any product):

| Setting | Value | Meaning |
|---|---|---|
| Maximum limit | 8 °C | Above this: high temperature alert |
| Cooling ON at | 6.5 °C | Starts **before** the limit is crossed |
| Target | 5 °C | What we aim for |
| Cooling OFF at | 4.5 °C | Stops here |
| Minimum limit | 2 °C | At or below: cooling forced OFF, low alert |
| Minimum OFF time | 30 s demo, 180 s or more for a compressor | Protects equipment |
| Minimum ON time | 30 s demo | Stops rapid switching |
| Recovery timeout | 10 min | Still too hot while cooling: cooling failure alert |

The gap between 6.5 and 4.5 is **hysteresis**. With a single switching point, the relay would click on and off constantly.

Rules, highest priority first:

1. **Sensor failed** (for DS18B20: a reading of −127 °C, or a stuck power-on value of 85 °C): run a fixed timed cycle, sound the buzzer, raise a critical alert. A person must check it. Running nonstop could freeze the product and staying off could overheat it.
2. **Too cold:** cooling OFF at once, even if the minimum ON time is not over.
3. **Manual mode:** follow the user, but rule 2 and the minimum OFF time still apply. Returns to automatic after 15 minutes.
4. **Automatic mode:** use the ON and OFF values above.

**Colours:** green is normal; orange is within the warning margin of a limit (1 °C by default, smaller for narrow ranges such as bananas), or abnormal humidity; red is outside a limit, or a sensor, cooling or power fault.

## 6. Technology choices

| Area | Choice | Why |
|---|---|---|
| Frontend | React with Vite, React-Bootstrap | Ready-made components, less CSS to write |
| Charts | Recharts | Made for React |
| Map | Leaflet with OpenStreetMap | Free, no API key |
| Backend | Spring Boot 4.2, Maven, Java | Works with your installed Java 24 |
| Login | Spring Security, JWT, BCrypt password hashing | Standard and well documented |
| Database | MySQL | Already installed |
| Device firmware | Arduino IDE, `MQTT` library by Joel Gaehwiler | Can send with delivery confirmation (QoS 1); the popular PubSubClient cannot |
| Broker while developing | Mosquitto on your laptop | Free, works offline |
| Broker in the cloud | EMQX Cloud Serverless | Free monthly quota, simple username and password |
| ML | Python, pandas, scikit-learn, FastAPI. Random Forest and Gradient Boosting were compared, and Gradient Boosting was chosen (Phase 6) | Already installed, easy to explain |
| Chatbot | Claude API with the official Java SDK | See below |
| Email | Spring Mail with a Gmail app password | Free for demo volumes |
| Reports | CSV, plus PDF with OpenPDF | Free Java library |

### Cloud broker comparison

| Option | Cost | Difficulty | Verdict |
|---|---|---|---|
| **EMQX Cloud Serverless** | Free monthly: 1 million connection minutes, 1 GB traffic. No card needed with spend limit 0 | Easy | **Recommended** |
| AWS IoT Core | New accounts get credits; the free plan lasts 6 months | Harder: each device needs certificates | Use if your college requires AWS |
| HiveMQ Cloud Serverless | Was free | Easy | **Do not use:** retires on 31 December 2026 |

Rough traffic estimate: one device sending every 5 seconds uses about 300 MB a month counting both directions, so the free 1 GB covers two or three devices. Sending every 10 seconds halves that.

"Cloud" storage: the database runs on your laptop during development. How to put it and the application on a server is described in [phase8-deployment.md](phase8-deployment.md).

### Chatbot model and cost

The model name is one setting, so you can change it at any time.

| Model | Price per million tokens (input / output) | About 500 questions |
|---|---|---|
| `claude-opus-5-6` (default) | $4 / $20 | about $14 |
| `claude-haiku-5-5` (budget) | $0.10 / $0.50 | under $1 |

The last column is an estimate that assumes 4,000 input and 600 output tokens per question. Actual use varies. The API is pay-as-you-go and billed separately from a claude.ai chat plan. Opus 5.6 requires 30-day data retention, so do not send it real personal data.

## 7. Users and security

| Role | Can do |
|---|---|
| Admin | Manage users, devices, products and limits; see everything |
| Warehouse Manager | Assigned storage units, their shipments, alerts, chatbot |
| Transport Manager | Assigned shipments, GPS routes, history, alerts, chatbot |

- A newly registered account stays **pending** until an Admin gives it a role. Otherwise anyone could register as Admin.
- Passwords and API keys live in environment variables or hashed in the database, never in React or in Git.

## 8. Database outline (details in [phase2-database.md](phase2-database.md))

Your 13 tables, plus two more: `devices` (each ESP32 board) and `user_assignments` (who looks after which unit or shipment).

A **storage unit** (room, box or truck container) has one device with several sensors. A **shipment** sits in a unit for a period of time. Each reading is saved with its unit and with the shipment that was in it at that time.

## 9. Honest limits (say these in your presentation)

- **A fan alone cannot cool below room temperature.** For the demo use an insulated box with ice packs, where the relay-controlled fan pushes cold air around. A Peltier module is the alternative, but it needs a high-current 12 V supply and may not reach 5 °C in a warm room.
- The relay switches **12 V DC only**. No mains wiring in this project.
- There is no real spoilage dataset, so the ML model learns from **simulated data**. Its accuracy shows how well it learned our simulation, not how well it predicts real spoilage. It never declares a product safe.
- GPS modules work poorly indoors, so the demo uses a simulated route.
- Predictive maintenance uses clear rules (longer run times, frequent cycling, slower recovery), not ML.

## 10. Folder structure

```
SmartCold/
├── frontend/src/{components, pages, chatbot, services}, App.jsx
├── backend/src/main/java/com/smartcold/
│     {controller, service, repository, entity, dto, security,
│      config, mqtt, chatbot, exception}
├── iot/
│   ├── esp32_code/
│   └── simulator/          (added: pretend device)
├── ml-model/{dataset/, train_model.py, predict.py, api.py}
├── database/{schema.sql, sample_data.sql}
├── deployment/{docker-compose.yml, create_env.py, smoke_test.py}
├── .github/workflows/tests.yml
└── documentation/{architecture.md, setup.md, api_documentation.md, diagrams/}
```

Each folder is created in its own phase. On your laptop: website port 5173, backend 8081, MQTT broker 1884, prediction service 8090, MySQL 3306.

## 11. Phases

| Phase | You will be able to show |
|---|---|
| 1. Planning | These diagrams and decisions |
| 2. Database | Tables with sample data in MySQL |
| 3. Backend | APIs answering in Postman |
| 4. Frontend | Dashboard showing database data |
| 5. IoT | Live readings and automatic cooling (simulator first, then hardware) |
| 6. ML | Risk level with reasons |
| 7. Chatbot | Answers from live data |
| 8. Testing and deployment | Full demo, online |

## 12. Check your understanding (likely viva questions)

1. **Why is the cooling logic on the ESP32 and not the server?** So cooling continues when the internet or server fails.
2. **What is MQTT and why use it?** A lightweight publish/subscribe messaging protocol that suits small devices on weak networks.
3. **What is hysteresis?** Different ON and OFF temperatures, to stop rapid switching.
4. **Can the chatbot turn on cooling?** No. It only has read-only access.

## Sources (checked 23 December 2026)

- [HiveMQ Cloud Serverless retirement](https://docs.hivemq.com/hivemq-cloud/index.html)
- [EMQX Cloud plans](https://docs.emqx.com/en/cloud/latest/price/plans.html) and [free Serverless sign-up](https://www.emqx.com/en/cloud/serverless-mqtt)
- [AWS IoT Core pricing](https://aws.amazon.com/iot-core/pricing/)
- [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [Claude models and pricing](https://platform.claude.com/docs/en/models/overview)
