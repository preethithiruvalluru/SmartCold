# Phase 5: IoT (devices, automatic cooling, MQTT, email)

## 1. Objective

Devices now send readings by themselves, switch the cooling automatically, and keep working without internet. You can use **simulated devices** (no hardware needed), a **real ESP32**, or both.

## 2. Requirements

| Needed | Status |
|---|---|
| Phases 2 to 4 | Done. The backend and website were changed, so stop them and start them again |
| Mosquitto 2.1.4 (MQTT broker) | Installed on this laptop in this phase |
| Python library `paho-mqtt` 2.2.0 | Installed. On another computer, `run_simulator.cmd` downloads it |
| Arduino IDE 2 and ESP32 parts | Only for the real ESP32 (section 10) |

**About Mosquitto:** its installer also created a Windows service that starts with Windows and listens on port 1883, only on this laptop. SmartCold does not use it. Our own broker uses port **1884** and starts only when you start it. If you don't want the service, open **Services** in Windows, find **Mosquitto Broker** and set **Startup type** to **Manual**.

## 3. Folder structure

```
SmartCold/
  start_all.cmd                 opens broker, backend, website and simulator
  iot/
    setup_iot.cmd               run once: creates the MQTT passwords
    run_broker.cmd              MQTT broker, only for this laptop
    run_broker_lan.cmd          MQTT broker for the real ESP32 in your Wi-Fi
    run_simulator.cmd           four simulated devices
    broker/                     broker settings, and who may use which topic
    simulator/
      simulator.py              a small model of a cold room and the MQTT connection
      cooling.py                cooling rules
      test_cooling.py           tests of the cooling rules
    esp32_code/smartcold_esp32/
      smartcold_esp32.ino       main program: control, buzzer, button
      CoolingController.h       cooling rules, the same as cooling.py
      Sensors.h                 temperature, humidity, door, power, GPS
      Records.h                 messages as JSON
      OfflineStore.h            keeps readings in flash memory
      CloudLink.h               Wi-Fi and MQTT
      config.h                  pins and times
      secrets.example.h         example of the private settings
    private/                    created by setup_iot.cmd. NEVER publish it
  backend/.../mqtt/             receives messages, sends settings and commands
  backend/.../service/AlertMailer.java   alert emails
```

## 4. How it works

**Device → MQTT broker → backend → MySQL → website**, and settings go the other way.

| Topic (after `smartcold/{device}/`) | Direction | Content |
|---|---|---|
| `telemetry` | device → server | A reading every 5 seconds, and at once when something changes |
| `event` | device → server | Cooling ON or OFF with the reason, and answers to commands |
| `status` | device → server | Online or offline. The broker sends "offline" itself if the connection breaks |
| `config` | server → device | Limits and mode. The broker keeps the last one for the device |
| `config/ack` | device → server | "I use these settings now" |
| `command` | server → device | Manual ON or OFF. It is valid for a few seconds only |

### Cooling rules (they run on the device)

| Rule | Example (vaccine room) | Why |
|---|---|---|
| Hysteresis | ON at 6.5 °C, OFF at 4.5 °C | With one single value the cooling would switch all the time |
| Shortest OFF time | 3 minutes | A compressor must rest before it starts again |
| Shortest ON time | 1 minute | No very short runs |
| Too cold | OFF at the lowest limit, always | Vaccines must not freeze. This is stronger than the shortest ON time |
| Sensor failed | **Safe mode**: 5 min ON, 10 min OFF | Without a value, neither "always ON" nor "always OFF" is safe |
| Manual mode | Ends 15 minutes after the last ON or OFF, or after a restart | Nobody can forget it |

A manual command never reaches the relay directly. The backend checks the role and the mode, the ESP32 checks its own rules, and then the ESP32 decides and answers.

### Without internet

1. The control does not notice. On the ESP32 it runs on a different processor core than the network.
2. Readings are stored on the device: up to about 16 hours on the ESP32. When the memory is full, the oldest are deleted.
3. When the connection is back, the newest reading goes first and then the stored ones.
4. Every message has its own ID. If one arrives twice, the backend stores it once.

If the **backend or MySQL** is stopped, the broker keeps the messages until it is back.

If the power of the ESP32 fails while it is offline, the last minute of readings can be lost. Cooling switches are saved at once.

## 5. Complete code

All files are in the folders above and are complete. Read them in this order: `cooling.py` → `simulator.py` → `CoolingController.h` → `smartcold_esp32.ino` → `CloudLink.h` → `MqttMessageHandler.java`.

## 6. Installation

On this laptop, do this **once**: double-click `iot\setup_iot.cmd`. It creates a random password for each device and for the backend. Expected:

```
Ready. Logins for 5 devices and the backend are saved in iot\private.
For the real ESP32: open esp32_code\smartcold_esp32\secrets.h and type your Wi-Fi name and password.
```

On another computer, first install Mosquitto from <https://mosquitto.org/download/> (Windows 64-bit) with the standard settings.

## 7. Run it (simulator)

1. Close the old backend and website windows.
2. Double-click `start_all.cmd` in the `SmartCold` folder. Four windows open.
3. In the window **SmartCold backend**, type the database password as before.
4. Log in at <http://localhost:5173> as `admin@smartcold.example`.

You can also start the four files one by one: `iot\run_broker.cmd`, `backend\run_backend.cmd`, `frontend\run_frontend.cmd`, `iot\run_simulator.cmd`.

## 8. Expected output

Simulator window:

```
SmartCold simulator. All values are SIMULATED. Type help for the commands, quit to stop.
SIM-001: connected
SIM-001: new settings, version 1: 2 to 8 °C, ON at 6.5, OFF at 4.5, mode AUTO
```

Backend window: `Connected to the MQTT broker at tcp://127.0.0.1:1884`

Website: four devices are **online**, and the values change every 5 seconds. They are marked **Simulated data**. `ESP32-001` stays offline until you connect a real board.

## 9. Test it

**First make the waiting times short for the demonstration.** On **Temperature control** choose *Vaccine cold room* → **Change settings**, and set shortest ON time and shortest OFF time to `10` seconds. Otherwise the cooling rests for the first 3 minutes after every start, which is correct for a real compressor.

Then type the commands in the **simulator** window. Watch **Live monitoring**, **Alerts** and **Temperature control**.

| Type this | Expected |
|---|---|
| `temp 1 7` | Cooling switches ON, and the temperature falls about 1 °C per minute. At 4.5 °C it switches OFF. Cooling history shows both |
| `temp 1 9.4` | Red card, alerts "High temperature" and "Shipment violation" |
| `door 2 open`, later `door 2 close` | The truck warms up faster. After the time in its settings a door alert opens, and it closes by itself |
| `sensor 1 fail`, later `sensor 1 ok` | "No value", critical alert, Safe mode. The alert closes when the sensor works |
| `power 4 off`, later `power 4 on` | Critical alert "Power failure" |
| `cooling 1 broken`, then `temp 1 9` | After 10 minutes: "Cooling failure". You can shorten the time under **Change settings** |
| `wifi 3 off`, wait 1 minute, `wifi 3 on` | Offline within seconds. Afterwards the graph has **no gap**: the stored readings were uploaded |

**Manual cooling:** on **Temperature control**, choose **Change to manual mode**, then **Switch cooling ON**. Switch it OFF and at once ON again: the device refuses, because the cooling must rest first.

**Stop the backend** with Ctrl+C for one minute and start it again. The graph has no gap here either.

**Tests of the cooling rules:** open a terminal in `iot\simulator` and run `python test_cooling.py`. Expected: `Ran 13 tests` and `OK`.

## 10. Real ESP32

Do this only when you have the parts. The list is in `setup.md`.

### Safety

- Use **only low voltage**: USB and a 12 V DC adapter for a fan or a Peltier element.
- **Never connect mains voltage (230 V), a refrigerator or a compressor to this relay.** That needs a suitable, isolated controller and a qualified electrician.
- A Peltier element needs a heat sink with a fan, and a relay and adapter that are made for its current.
- This is a study project. It is not certified to protect real medicine or food.

### Wiring

![Wiring plan](diagrams/wiring.svg)

| Part | Pin of the part | ESP32 |
|---|---|---|
| DS18B20 (temperature) | red / black / yellow | 3V3 / GND / GPIO 4, and 4.7 kΩ between yellow and 3V3 |
| DHT22 (humidity) | + / − / out | 3V3 / GND / GPIO 27 |
| Reed switch (door) | two wires | GPIO 33 and GND. Magnet near = door closed |
| Relay module | VCC / GND / IN | 5V / GND / GPIO 26 |
| Fan | 12 V + → COM, NO → fan +, fan − → 12 V − | not connected to the ESP32 |
| Active buzzer | + / − | GPIO 25 / GND |
| Power sensor (optional) | 5 V adapter → 10 kΩ → GPIO 34 → 10 kΩ → GND | set `HAS_MAINS_SENSOR` to `true` |
| GPS (optional) | TX / RX | GPIO 16 / GPIO 17, set `HAS_GPS` to `true` |

The power sensor makes sense only if the ESP32 has a battery backup. Without it, a power cut switches the ESP32 off, and the website reports "Device offline".

### Install the tools

**Check your free disk space first.** Drive C: has only about 9 GB free, and the ESP32 package is a download of more than 1 GB that needs several GB on the disk.

1. Install [Arduino IDE 2](https://www.arduino.cc/en/software/).
2. In the IDE open **Boards Manager**, search `esp32`, and install **esp32 by Espressif Systems**, version 3.3.13.
3. Open **Library Manager** and install these. If it asks about dependencies, choose **Install all**.

| Library | Author | Version tested |
|---|---|---|
| MQTT | Joel Gaehwiler | 2.6.0 |
| ArduinoJson | Benoit Blanchon | 7.4.3 |
| DallasTemperature | Miles Burton | 4.1.0 |
| OneWire | Paul Stoffregen | 2.3.8 |
| DHT sensor library | Adafruit | 1.4.7 |
| TinyGPSPlus | Mikal Hart | 1.0.3 |

### Upload the program

1. Open `iot\esp32_code\smartcold_esp32\secrets.h`. Type your Wi-Fi name and password. The ESP32 needs **2.4 GHz** Wi-Fi.
2. Check `MQTT_HOST`. It must be the address of your laptop: run `ipconfig` and look for **IPv4 Address** under Wi-Fi.
3. Open `smartcold_esp32.ino` in the Arduino IDE. In `config.h`, set parts you don't have to `false`.
4. Choose **Tools → Board → ESP32 Dev Module** and your **Port**, and click **Upload**. If it stays at "Connecting...", hold the **BOOT** button until it continues.
5. Close the window of `run_broker.cmd` and start `iot\run_broker_lan.cmd`. If the Windows firewall asks, allow **private networks only**.
6. Open the **Serial Monitor** at **115200 baud**.

Expected:

```
SmartCold 1.0.0, device ESP32-001
Connected. Address of this board: 192.168.1.50
New settings, version 1: 2.0 to 8.0 C, mode AUTO
```

On the website, `ESP32-001` is online, and **Demo box (hardware)** shows your real temperature without the mark "Simulated data".

### Test the hardware

| Do this | Expected |
|---|---|
| Hold the DS18B20 in your warm hand | Above 6.5 °C the relay clicks and the fan starts. (At room temperature it is ON already) |
| Put the sensor in ice water | Below 4.5 °C the relay switches OFF |
| Pull out the yellow wire of the DS18B20 | Within 10 seconds: buzzer, Safe mode and a critical alert |
| Remove the magnet | The door is open on the website |
| Switch off your Wi-Fi router for 2 minutes | The blue light blinks, the relay still works, and the graph has no gap later |
| Press BOOT shortly | The buzzer is silent for 10 minutes. In manual mode: cooling ON or OFF |
| Hold BOOT for 3 seconds | Changes between automatic and manual, also without internet |

If the fan runs when it should be OFF, change `RELAY_ACTIVE_LOW` to `false` in `config.h` and upload again.

## 11. Email alerts (optional)

The backend can send one email for each new warning or critical alert. It goes to Admins and to the managers of that unit. The demo users have addresses ending in `.example`, which do not exist, so add your own address.

1. In your Google account switch on **2-Step Verification**. Then create an app password at <https://myaccount.google.com/apppasswords>. Never use your normal password here.
2. Run these commands with your own address:

```powershell
setx SMARTCOLD_MAIL_USERNAME "your-address@gmail.com"
```

```powershell
setx SMARTCOLD_ALERT_EMAILS "your-address@gmail.com"
```

3. Close the backend window and start `run_backend.cmd` again **from a new window**. It now also asks for the app password. The password is not saved.
4. In the simulator type `power 4 off`. After about 15 seconds the backend shows `Sent an alert email`.

The same kind of problem at the same unit is not mailed again within 10 minutes. To switch emails off, run this and start the backend again from a new window:

```powershell
[Environment]::SetEnvironmentVariable("SMARTCOLD_MAIL_USERNAME", $null, "User")
```

## 12. Broker in the cloud (optional, not needed now)

For devices outside your Wi-Fi you need a broker on the internet, for example [EMQX Cloud Serverless](https://www.emqx.com/en/cloud/serverless-mqtt). Set its spend limit to 0. Then:

- `secrets.h`: the address of the cloud broker, port `8883`, `MQTT_USE_TLS` `true`
- backend: environment variables `SMARTCOLD_MQTT_URL` = `ssl://address:8883` and `SMARTCOLD_MQTT_PASSWORD`
- the same user names and access rules as in `iot\broker\acl.txt`

The complete steps are in [phase8-deployment.md](phase8-deployment.md), part D.

## 13. If something goes wrong

| Problem | What to do |
|---|---|
| "Run setup_iot.cmd first" | Double-click `iot\setup_iot.cmd` |
| The website says "the MQTT broker is not running" | Start `iot\run_broker.cmd` |
| "Only one usage of each socket address" | The broker is already running in another window |
| Simulator: "the broker refused the login" | Run `setup_iot.cmd`, then start the broker, backend and simulator again |
| Devices online, but no values | Read the backend window. If it shows "Access denied", the database password was wrong |
| ESP32: "Searching for the Wi-Fi" | Check name and password in `secrets.h`. 5 GHz does not work |
| ESP32: "no connection to the broker" | Is `run_broker_lan.cmd` running? Is `MQTT_HOST` still the address of the laptop? It can change. Does the firewall allow Mosquitto in private networks? |
| ESP32: Temperature shows "No value" | Check the 4.7 kΩ resistor and the three wires |
| No port in the Arduino IDE | Use a USB **data** cable. Some boards need the CP210x or CH340 driver |
| Arduino IDE: the path is too long | Copy the folder `smartcold_esp32` to a short path such as `C:\smartcold_esp32` and open it there |
| Any other problem | Read the last lines in the window. The cause is usually there |

## 14. What was tested, and what was not

| Tested | How |
|---|---|
| Simulator → broker → backend → database, commands, alerts, offline time | Automatic tests with a separate test database |
| Broker, backend and database stopped for a while | No reading was lost or stored twice |
| ESP32 program | Compiled for the ESP32 board. The same code also ran on the laptop with pretend sensors and the real broker |
| Cooling rules in C++ and Python | 200,000 random steps, no difference |
| Emails | With a pretend mail server on the laptop |

**Not tested:** a real ESP32 board with real sensors, a cloud broker, and Gmail. You test these yourself with sections 10 to 12.

## 15. Next phases

Spoilage prediction and predictive maintenance: [phase6-ml.md](phase6-ml.md). Chatbot: [phase7-chatbot.md](phase7-chatbot.md). Online version: [phase8-deployment.md](phase8-deployment.md). Since Phase 6, `start_all.cmd` opens five windows.

## 16. Viva questions

- **Why is the control on the ESP32 and not on the server?** It must work without internet and react at once.
- **What is hysteresis?** Two switching points instead of one. Between them nothing changes, so the cooling does not switch all the time.
- **Why MQTT and not HTTP?** Small messages, one open connection, the server can send to the device, and the broker keeps messages when the server is stopped.
- **What is QoS 1?** The message is sent again until it is confirmed. It can arrive twice, so every message has an ID.
- **What is a Last Will?** A message the device leaves at the broker. The broker sends it when the device disappears.
- **What happens if the temperature sensor breaks?** The value is not guessed. The device runs a fixed cycle, and a critical alert opens.
- **How do you stop a wrong device from sending data?** Each device has its own password and may use only its own topics.
- **Can the chatbot switch the cooling?** No. It will only read data. Commands need a manager on the website, and the ESP32 checks them again.
