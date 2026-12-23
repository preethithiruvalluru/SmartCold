"""Pretends to be ESP32 boards. Everything it sends is marked SIMULATED.

Each simulated board has a small model of a cold room (it warms up slowly, cooling and an open door
change the speed) and uses the same cooling rules and the same MQTT messages as the real ESP32.

  python simulator.py                      the four simulated devices
  python simulator.py --device ESP32-001   another device (it is stored as SIMULATED too)
  python simulator.py --speed 10           everything in the cold rooms happens 10 times faster
"""
import argparse
import json
import math
import random
import secrets
import sys
import threading
import time
from collections import deque
from datetime import datetime, timezone
from pathlib import Path

import paho.mqtt.client as mqtt

from cooling import CoolingController, Limits

FIRMWARE = "sim-1.0.0"
SEND_EVERY = 5              # seconds between readings
STORE_AT_MOST = 20_000      # messages kept while there is no connection
ACCOUNTS = Path(__file__).resolve().parent.parent / "private" / "accounts.json"

# start and outside temperature in °C, speeds in °C per minute at the start temperature
ROOMS = {
    "SIM-001": dict(start=5.0, outside=28, warms=0.35, cools=1.0, humidity=47),
    "SIM-002": dict(start=2.2, outside=32, warms=0.35, cools=1.0, humidity=58, gps=True),
    "SIM-003": dict(start=13.5, outside=28, warms=0.08, cools=0.25, humidity=92.5),
    "SIM-004": dict(start=-21.5, outside=28, warms=0.35, cools=1.0, humidity=62),
}
OTHER_ROOM = dict(start=5.0, outside=30, warms=0.4, cools=1.2, humidity=55)
DOOR_FACTOR = 8             # how much faster it warms up with an open door

# A straight line as an example route. It continues where the sample data ends.
ROUTE_START, ROUTE_END, ROUTE_KM = (17.385044, 78.486671), (16.506174, 80.648015), 250

HELP = """
What you can type (1 to 4 is the number of the device):
  door 1 open       door 1 close      the door
  sensor 1 fail     sensor 1 ok       the temperature sensor
  power 1 off       power 1 on        mains power (the board runs on its battery, the cooling does not)
  cooling 1 broken  cooling 1 ok      the cooling unit runs but does not cool
  cooling 1 weak                      it cools slowly, like an old machine (for the maintenance check)
  wifi 1 off        wifi 1 on         the internet connection
  temp 1 9.4                          jumps to a temperature
  list              shows all devices
  quit              stops the simulator
"""


def log(text):
    print(f"{datetime.now():%H:%M:%S}  {text}", flush=True)


class Device:
    """One simulated ESP32 board in its cold room."""

    def __init__(self, uid, password, host, port, tls, speed=1):
        self.uid, self.password, self.host, self.port, self.tls = uid, password, host, port, tls
        self.speed = speed
        room = ROOMS.get(uid, OTHER_ROOM)
        self.air, self.outside, self.cools = room["start"], room["outside"], room["cools"]
        self.warm_rate = room["warms"] / (room["outside"] - room["start"])      # per minute and degree
        self.normal_humidity = self.humidity = room["humidity"]
        self.route = 0.7 if room.get("gps") else None

        # Things you can break
        self.door_open = False
        self.sensor_works = self.power = self.wifi = True
        self.cooling_strength = 1       # 0 = broken

        self.control = CoolingController()
        self.config_version = 0
        self.has_settings = False
        self.boot_id, self.count = secrets.token_hex(4), 0
        self.lock = threading.RLock()
        self.live, self.stored = deque(), deque(maxlen=STORE_AT_MOST)
        self.sending = {}               # MQTT message number -> message, until the broker confirms it
        self.confirmed = deque()
        self.client, self.connected, self.connecting = None, False, False
        self.uploading = self.problem_shown = False
        self.last_try = self.last_sent = 0
        self.last_state = None

    def clock(self):
        """The time of the cold room. With --speed 10 it runs 10 times faster, so the rest times do too."""
        return time.monotonic() * self.speed

    # ---------------------------------------------------------------- the cold room

    def let_time_pass(self, seconds):
        minutes = seconds / 60
        self.air += (self.outside - self.air) * self.warm_rate * (DOOR_FACTOR if self.door_open else 1) * minutes
        if self.control.cooling and self.power:
            self.air -= self.cools * self.cooling_strength * minutes
        goal = 72 if self.door_open else self.normal_humidity
        self.humidity += (goal - self.humidity) * min(1, minutes / 2) + random.uniform(-0.1, 0.1)
        self.humidity = min(99, max(1, self.humidity))
        if self.route is not None and self.route < 1:
            self.route = min(1, self.route + 45 * seconds / 3600 / ROUTE_KM)

    def measure(self):
        return round(self.air + random.uniform(-0.04, 0.04), 2) if self.sensor_works else None

    # ---------------------------------------------------------------- one step of the board, every second

    def step(self, now, seconds):
        with self.lock:
            self.let_time_pass(seconds * self.speed)
            if self.control.update(self.measure(), self.clock()):
                self.cooling_switched()
            state = (self.control.cooling, self.control.mode, self.control.sensor_failed, self.door_open, self.power)
            if now - self.last_sent >= SEND_EVERY or state != self.last_state:
                self.last_sent, self.last_state = now, state
                self.add("telemetry", self.reading())
            self.exchange(now)

    def reading(self):
        c = self.control
        message = self.message(
            temperatureC=c.temperature, humidityPct=round(self.humidity, 1), doorOpen=self.door_open,
            coolingOn=c.cooling, mainsPower=self.power, sensorOk=not c.sensor_failed,
            configVersion=self.config_version)
        if self.route is not None:
            position = [round(a + (b - a) * self.route, 6) for a, b in zip(ROUTE_START, ROUTE_END)]
            message["gps"] = {"latitude": position[0], "longitude": position[1],
                              "speedKmph": 0 if self.route >= 1 else round(random.uniform(40, 50), 1)}
        return message

    def cooling_switched(self, request_id=None):
        c = self.control
        self.add("event", self.message(type="COOLING", action="ON" if c.cooling else "OFF", reason=c.reason,
                                       temperatureC=c.temperature, requestId=request_id))
        shown = "no value" if c.temperature is None else f"{c.temperature:.1f} °C"
        log(f"{self.uid}: cooling {'ON' if c.cooling else 'OFF'} at {shown} ({c.reason})")

    def message(self, **values):
        self.count += 1
        time_text = datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
        return {"messageId": f"{self.uid}-{self.boot_id}-{self.count}", "deviceId": self.uid, "source": "SIMULATED",
                "recordedAt": time_text, "mode": self.control.mode, **values}

    def topic(self, name):
        return f"smartcold/{self.uid}/{name}"

    # ---------------------------------------------------------------- MQTT

    def add(self, name, message):
        """New messages go out at once. Without a connection they are stored, like in the ESP32's memory."""
        (self.live if self.connected else self.stored).append((self.topic(name), json.dumps(message)))

    def exchange(self, now):
        self.forget_confirmed()
        if not self.connected:
            if self.wifi and not self.connecting and now - self.last_try >= 5:
                self.last_try = now
                self.connect()
            return
        # The newest reading first, then what was stored, a few messages at a time
        while (self.live or self.stored) and len(self.sending) < 20:
            item = self.live.popleft() if self.live else self.stored.popleft()
            info = self.client.publish(*item, qos=1)
            self.sending[info.mid] = item
            if not self.stored and not self.live and self.uploading:
                self.uploading = False
                log(f"{self.uid}: all stored messages are uploaded")

    def connect(self):
        """Connects in the background, so waiting for the network never stops the temperature control."""
        self.connecting = True
        threading.Thread(target=self.try_to_connect, daemon=True).start()

    def try_to_connect(self):
        self.close()
        client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=self.uid, reconnect_on_failure=False)
        client.username_pw_set(self.uid, self.password)
        if self.tls:
            client.tls_set()
        # The broker sends this for us if the connection breaks
        client.will_set(self.topic("status"), json.dumps({"online": False}), qos=1, retain=True)
        client.on_connect, client.on_disconnect = self.on_connect, self.on_disconnect
        client.on_message, client.on_publish = self.on_message, self.on_publish
        try:
            client.connect(self.host, self.port, keepalive=15)
            with self.lock:
                if self.wifi:
                    self.client = client
                    client.loop_start()
                else:
                    client.socket().close()
        except OSError:
            if not self.problem_shown:
                log(f"{self.uid}: no connection to the broker. It keeps controlling, stores readings and tries again.")
                self.problem_shown = True
        finally:
            self.connecting = False

    def close(self, politely=False):
        with self.lock:
            client, self.client, self.connected = self.client, None, False
        if client is None:
            return
        client.on_disconnect = None
        if politely:
            client.publish(self.topic("status"), json.dumps({"online": False}), qos=1, retain=True).wait_for_publish(2)
            client.disconnect()
        elif client.socket():
            client.socket().close()      # like pulling the plug: no goodbye to the broker

    def on_connect(self, client, _data, _flags, reason, _properties):
        with self.lock:
            if client is not self.client:
                return
            if reason.is_failure:
                if not self.problem_shown:
                    log(f"{self.uid}: the broker refused the login ({reason}). Run setup_iot.cmd, then restart the broker.")
                    self.problem_shown = True
                return
            client.publish(self.topic("status"), json.dumps({"online": True, "firmwareVersion": FIRMWARE}), qos=1, retain=True)
            client.subscribe([(self.topic("config"), 1), (self.topic("command"), 1)])
            self.connected, self.problem_shown, self.last_sent = True, False, 0
            waiting = len(self.stored)
            self.uploading = waiting > 0
            log(f"{self.uid}: connected" + (f", uploading {waiting} stored messages" if waiting else ""))

    def on_disconnect(self, client, *_):
        with self.lock:
            if client is self.client:
                self.connection_lost()

    def connection_lost(self):
        self.connected = False
        self.forget_confirmed()
        # Not confirmed means it may be lost, so send it again later. The server ignores duplicates.
        self.stored.extendleft(reversed([*self.sending.values(), *self.live]))
        self.sending.clear()
        self.live.clear()
        log(f"{self.uid}: connection lost. Automatic control goes on, readings are stored.")

    def on_publish(self, client, _data, mid, _reason, _properties):
        # Only note the number here. Waiting for our lock in this function could block the MQTT library.
        self.confirmed.append((client, mid))

    def forget_confirmed(self):
        while self.confirmed:
            client, mid = self.confirmed.popleft()
            if client is self.client:
                self.sending.pop(mid, None)

    def on_message(self, client, _data, message):
        try:
            content = json.loads(message.payload)
            with self.lock:
                if client is not self.client:
                    return
                if message.topic == self.topic("config"):
                    self.new_settings(content)
                elif message.topic == self.topic("command"):
                    self.command(content)
        except (ValueError, KeyError, TypeError) as e:
            log(f"{self.uid}: ignored a wrong message ({e})")

    def new_settings(self, content):
        limits = Limits(**{name: content[name] for name in Limits.__dataclass_fields__})
        version, problem = int(content["configVersion"]), limits.problem()
        if problem is None:
            if version != self.config_version:
                self.control.set_mode(content["mode"], self.clock())
                log(f"{self.uid}: new settings, version {version}: {limits.minTempC:g} to {limits.maxTempC:g} °C, "
                    f"ON at {limits.coolOnTempC:g}, OFF at {limits.coolOffTempC:g}, mode {self.control.mode}")
            self.control.limits = limits
            self.config_version, self.has_settings = version, True
        self.client.publish(self.topic("config/ack"), json.dumps(
            {"configVersion": version, "applied": problem is None, "problem": problem}), qos=1)

    def command(self, content):
        now, on = self.clock(), content["action"] == "ON"
        before = self.control.cooling
        answer = "EXPIRED" if time.time() > content["expiresAt"] else self.control.request_cooling(on, now)
        if self.control.cooling != before:
            self.cooling_switched(content["requestId"])
        log(f"{self.uid}: request for cooling {content['action']}: {answer}")
        self.client.publish(self.topic("event"), json.dumps(
            {"type": "COMMAND_RESULT", "requestId": content["requestId"], "accepted": answer == "ACCEPTED",
             "reason": answer, "waitSeconds": math.ceil(self.control.seconds_until_start(now) / self.speed)}), qos=1)

    # ---------------------------------------------------------------- what you type

    def change(self, what, value):
        with self.lock:
            if what == "temp":
                degrees = float(value)
                if not math.isfinite(degrees) or not -50 <= degrees <= 60:
                    raise ValueError
                self.air = degrees
                return
            if what == "cooling":
                self.cooling_strength = {"broken": 0, "weak": 0.55, "ok": 1}[value]
                return
            on = {"door": ("close", "open"), "sensor": ("fail", "ok"), "power": ("off", "on"),
                  "wifi": ("off", "on")}[what].index(value) == 1
            setattr(self, {"door": "door_open", "sensor": "sensor_works"}.get(what, what), on)
            if what == "wifi" and not on and self.connected:
                self.connection_lost()
                self.close()

    def summary(self):
        c = self.control
        broken = [text for bad, text in ((self.door_open, "door open"), (not self.sensor_works, "sensor failed"),
                                         (not self.power, "no mains power"), (self.cooling_strength == 0, "cooling broken"),
                                         (0 < self.cooling_strength < 1, "cooling weak"),
                                         (not self.wifi, "no Wi-Fi")) if bad]
        shown = "  none  " if c.temperature is None else f"{c.temperature:6.1f}°C"
        return (f"{self.uid:<10} {shown} {self.humidity:4.0f}%  cooling {'ON ' if c.cooling else 'OFF'}  {c.mode:<6}  "
                f"{'connected' if self.connected else f'offline, {len(self.stored)} stored'}  {', '.join(broken)}")


def show(devices):
    print()
    for number, device in enumerate(devices, 1):
        print(f"  {number}  {device.summary()}")
    print(flush=True)


def handle_input(line, devices):
    """Returns False when the simulator should stop."""
    words = line.lower().split()
    if not words:
        return True
    if words[0] in ("quit", "exit"):
        return False
    if words[0] == "list":
        show(devices)
    elif words[0] == "help":
        print(HELP)
    else:
        try:
            what, number, value = words
            if int(number) < 1:
                raise ValueError
            devices[int(number) - 1].change(what, value)
            log(f"{devices[int(number) - 1].uid}: {what} {value}")
        except (ValueError, KeyError, IndexError):
            print("I did not understand that. Type help to see the examples.")
    return True


def run(devices, stop):
    last = time.monotonic()
    begin = last
    for device in devices:
        device.control.begin(device.clock())
        device.connect()
    while not stop.wait(1):
        now = time.monotonic()
        for device in devices:
            # The first settings come from the server. Without them, the demonstration values are used after 10 s.
            if device.has_settings or now - begin > 10:
                device.step(now, now - last)
            elif not device.connected:
                device.exchange(now)
        last = now


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--device", action="append", help="device ID, can be repeated")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=1884)
    parser.add_argument("--tls", action="store_true", help="encrypted connection, for a cloud broker (port 8883)")
    parser.add_argument("--speed", type=float, default=1, help="1 to 20, how fast time passes in the cold rooms")
    options = parser.parse_args()
    if not 1 <= options.speed <= 20:
        sys.exit("--speed must be between 1 and 20")
    if not ACCOUNTS.exists():
        sys.exit("Run setup_iot.cmd first.")
    accounts = json.loads(ACCOUNTS.read_text(encoding="utf-8"))
    names = options.device or list(ROOMS)
    unknown = [n for n in names if n not in accounts]
    if unknown:
        sys.exit(f"No password for {', '.join(unknown)}. Run: setup_iot.cmd --add {unknown[0]}")

    print("SmartCold simulator. All values are SIMULATED. Type help for the commands, quit to stop.\n")
    devices = [Device(n, accounts[n], options.host, options.port, options.tls, options.speed) for n in names]
    stop = threading.Event()
    worker = threading.Thread(target=run, args=(devices, stop), daemon=True)
    worker.start()
    try:
        for line in sys.stdin:
            if not handle_input(line, devices):
                break
    except KeyboardInterrupt:
        pass
    stop.set()
    worker.join(5)
    for device in devices:
        device.close(politely=device.connected)
    print("The simulator has stopped.")


if __name__ == "__main__":
    main()
