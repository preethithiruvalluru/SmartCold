# SmartCold: Setup

## Already on this laptop (checked 23 December 2026)

| Software | Version | Notes |
|---|---|---|
| Java (JDK) | 24.0.2 | Works with Spring Boot 4.2. Java 24 no longer gets updates; JDK 25 (long-term support) is an optional upgrade. |
| Maven | 3.9.12 | Ready |
| Node.js / npm | 24.14.0 / 11.9.0 | Ready |
| Python | 3.13.7 | pandas, numpy, scikit-learn, fastapi and uvicorn already installed |
| MySQL Server + Workbench | 8.0.44, service running | Fine for local work. MySQL 8.0 support ended in April 2026, so use 8.4 LTS for anything online. |
| Git | 2.53.0 | Ready |
| Editor | Cursor | Ready |

**Nothing needs installing for Phase 2.**

## Install later

| When | What |
|---|---|
| Phase 3 | [Postman](https://www.postman.com/downloads/) desktop app and a free account (API testing) |
| Phases 6 and 7 | Nothing. The libraries are already downloaded |
| Phase 8 | Nothing on the laptop. Docker is needed only on the server |
| Phase 5 | Mosquitto and Python `paho-mqtt` (both installed). Arduino IDE 2 only for a real ESP32: see `phase5-iot.md` |

## Accounts needed later

| When | Account | Cost |
|---|---|---|
| Phase 8, only for a real ESP32 online | EMQX Cloud | Free quota; set spend limit to 0 |
| Phase 8, only for the online version | A cloud server and a domain name | See `phase8-deployment.md`, part C |
| Phase 7, only for AI answers | Claude Console (API) | Pay-as-you-go |

## Hardware list (needed in Phase 5; order early if you want real hardware)

The whole project also works with the simulator, so hardware delays will not block you.

| Item | Qty | Purpose |
|---|---|---|
| ESP32 DevKit (ESP32-WROOM-32) | 1 | Controller |
| DS18B20 waterproof probe | 1 | Temperature |
| 4.7 kΩ resistor | 1 | Needed by DS18B20 |
| DHT22 module | 1 | Humidity |
| Magnetic reed switch | 1 | Door open/closed |
| 1-channel relay module that works with 3.3 V signals | 1 | Switches the fan |
| 12 V DC fan | 1 | Cooling demo |
| 12 V DC adapter | 1 | Fan power |
| Active buzzer | 1 | Local alarm |
| Insulated box and ice packs | 1 set | Demo cold chamber |
| Breadboard, jumper wires, USB **data** cable | 1 set | Wiring and programming |
| Battery backup (UPS/boost board with 18650 cell) | 1 | Keeps ESP32 alive in a power cut |
| Two resistors for a voltage divider | 2 | 10 kΩ each. Power-failure detection |
| DS3231 clock module (optional) | 1 | Correct time when offline |
| NEO-6M GPS module (optional) | 1 | Real location outdoors |

## How to view the Phase 1 work

Open `architecture.md` in Cursor and press `Ctrl+Shift+V` for the formatted view. The two files in `diagrams/` open in any web browser and can be inserted into Word or PowerPoint.
