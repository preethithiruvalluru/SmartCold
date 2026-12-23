// SmartCold: automatic cooling control and monitoring with an ESP32.
//
// Core 1 (loop):    sensors -> cooling rules -> relay and buzzer. Works without internet.
// Core 0 (network): Wi-Fi, MQTT, and storing readings while offline.
// The two cores talk only through two queues.
//
// SAFETY: the relay may switch only a 12 V DC fan or Peltier element. Never connect mains voltage.

#include <Preferences.h>
#include <driver/gpio.h>

#include "CloudLink.h"
#include "CoolingController.h"
#include "Records.h"
#include "Sensors.h"
#include "config.h"

CoolingController controller(SAFE_ON_SECONDS, SAFE_OFF_SECONDS, MANUAL_SECONDS);
Sensors sensors;
CloudLink cloud;
Preferences memory;  // keeps the settings when the power is off
QueueHandle_t outbox, inbox;

uint32_t bootId, messageNumber = 0, configVersion = 0;
uint32_t lastSend = 0, mutedAt = 0, doorOpenedAt = 0, buttonSince = 0;
bool muted = false, doorOpen = false, mainsPower = true, buttonHandled = false;

uint64_t nowMs() { return esp_timer_get_time() / 1000; }  // 64 bits, so it never starts again at 0

void applyRelay() {
  bool level = controller.cooling() != RELAY_ACTIVE_LOW;
  gpio_set_level((gpio_num_t)PIN_RELAY, level);
}

Record newRecord(Kind kind) {
  Record r;
  r.kind = kind;
  r.bootId = bootId;
  r.number = ++messageNumber;
  r.time = clockIsSet() ? time(nullptr) : 0;
  r.uptime = uptimeSeconds();
  r.mode = controller.mode();
  r.reason = controller.reason();
  r.coolingOn = controller.cooling();
  r.temperatureC = controller.temperature();
  r.configVersion = configVersion;
  return r;
}

void put(const Record &r) {
  if (xQueueSend(outbox, &r, 0) != pdTRUE) Serial.println("Warning: the network task is too slow, a message is lost");
}

void sendReading() {
  lastSend = millis();
  Record r = newRecord(Kind::READING);
  r.humidityPct = sensors.humidity();
  r.doorOpen = doorOpen;
  r.mainsPower = mainsPower;
  r.sensorOk = !controller.sensorFailed();
  if (sensors.hasPosition()) {
    r.hasPosition = true;
    r.latitude = sensors.gps.location.lat();
    r.longitude = sensors.gps.location.lng();
    r.speedKmph = sensors.gps.speed.kmph();
  }
  put(r);
}

void coolingSwitched(const char *requestId = "") {
  applyRelay();
  Record r = newRecord(Kind::COOLING);
  strlcpy(r.requestId, requestId, sizeof r.requestId);
  put(r);
  sendReading();
  Serial.printf("Cooling %s (%s)\n", controller.cooling() ? "ON" : "OFF", text(controller.reason()));
}

// ---- Settings and commands from the website ----

void applySettings(const ServerMessage &m) {
  bool changed = !(m.limits == controller.currentLimits());
  if (m.configVersion != configVersion) {
    if (m.mode != controller.mode()) controller.setMode(m.mode, nowMs());
    configVersion = m.configVersion;
    memory.putUInt("version", configVersion);
    Serial.printf("New settings, version %lu: %.1f to %.1f C, mode %s\n", (unsigned long)configVersion,
                  m.limits.minTempC, m.limits.maxTempC, text(controller.mode()));
  }
  if (changed) {
    controller.setLimits(m.limits);
    memory.putBytes("limits", &m.limits, sizeof m.limits);
  }
  put(newRecord(Kind::SETTINGS_APPLIED));
  sendReading();
}

void handleCommand(const ServerMessage &m) {
  bool before = controller.cooling();
  Record r = newRecord(Kind::COMMAND_ANSWER);
  bool expired = clockIsSet() && (uint32_t)time(nullptr) > m.expiresAt;
  r.answer = expired ? Answer::EXPIRED : controller.requestCooling(m.coolingOn, nowMs());
  r.waitSeconds = controller.secondsUntilStart(nowMs());
  strlcpy(r.requestId, m.requestId, sizeof r.requestId);
  if (controller.cooling() != before) coolingSwitched(m.requestId);
  put(r);
}

// ---- BOOT button: short press = silence the buzzer (in manual mode: cooling ON/OFF),
//      hold for 3 seconds = change between automatic and manual. Works without internet. ----

void checkButton() {
  bool pressed = digitalRead(PIN_BUTTON) == LOW;
  if (pressed) {
    if (buttonSince == 0) {
      buttonSince = millis() | 1;
      buttonHandled = false;
    } else if (!buttonHandled && millis() - buttonSince > 3000) {
      buttonHandled = true;
      controller.setMode(controller.mode() == Mode::MANUAL ? Mode::AUTO : Mode::MANUAL, nowMs());
      Serial.printf("Button: mode is now %s\n", text(controller.mode()));
      sendReading();
    }
  } else if (buttonSince != 0) {
    bool shortPress = !buttonHandled && millis() - buttonSince > 50;
    buttonSince = 0;
    if (!shortPress) return;
    if (controller.mode() == Mode::MANUAL) {
      Answer answer = controller.requestCooling(!controller.cooling(), nowMs());
      Serial.printf("Button: %s\n", text(answer));
      if (answer == Answer::ACCEPTED) coolingSwitched();
    } else {
      muted = true;
      mutedAt = millis();
      Serial.println("Button: the buzzer is silent for 10 minutes");
    }
  }
}

void updateBuzzer() {
  if (muted && millis() - mutedAt > MUTE_MS) muted = false;
  bool doorTooLong = doorOpen && (millis() - doorOpenedAt) / 1000 >= controller.currentLimits().doorOpenAlertSeconds;
  bool alarm = controller.sensorFailed() || controller.outsideLimits() || controller.coolingFailed() || !mainsPower || doorTooLong;
  digitalWrite(PIN_BUZZER, alarm && !muted && millis() % 2000 < 300);
}

void watchDoorAndPower() {
  static uint32_t changedAt = 0;
  bool door = sensors.doorOpen(), mains = sensors.mainsPower();
  if (door == doorOpen && mains == mainsPower) {
    changedAt = millis();
  } else if (millis() - changedAt > 100) {  // stable for 0.1 s, so contact bounce is ignored
    if (door && !doorOpen) doorOpenedAt = millis();
    doorOpen = door;
    mainsPower = mains;
    sendReading();
  }
}

void networkTask(void *) {
  cloud.begin(outbox, inbox);
  while (true) {
    cloud.step();
    delay(20);
  }
}

void setup() {
  // The relay first: the cooling stays OFF until the rules have decided
  gpio_reset_pin((gpio_num_t)PIN_RELAY);
  applyRelay();
  pinMode(PIN_RELAY, OUTPUT);
  applyRelay();
  pinMode(PIN_BUZZER, OUTPUT);
  pinMode(PIN_BUTTON, INPUT_PULLUP);

  Serial.begin(115200);
  Serial.printf("\nSmartCold %s, device %s\n", FIRMWARE_VERSION, DEVICE_ID);
  bootId = esp_random();

  memory.begin("smartcold");
  Limits saved;
  if (memory.getBytes("limits", &saved, sizeof saved) == sizeof saved && saved.problem() == nullptr) {
    controller.setLimits(saved);
    configVersion = memory.getUInt("version", 0);
    Serial.printf("Saved settings, version %lu\n", (unsigned long)configVersion);
  }
  controller.begin(nowMs());
  sensors.begin();

  outbox = xQueueCreate(60, sizeof(Record));
  inbox = xQueueCreate(8, sizeof(ServerMessage));
  xTaskCreatePinnedToCore(networkTask, "network", 12288, nullptr, 1, nullptr, 0);
  enableLoopWDT();  // restarts the board if the control ever hangs. The relay is then OFF
}

void loop() {
  ServerMessage m;
  while (xQueueReceive(inbox, &m, 0) == pdTRUE) {
    if (m.isCommand) {
      handleCommand(m);
    } else {
      applySettings(m);
    }
  }

  float celsius;
  if (sensors.newTemperature(celsius)) {
    Mode modeBefore = controller.mode();
    if (controller.update(celsius, nowMs())) {
      coolingSwitched();
    } else if (controller.mode() != modeBefore) {
      sendReading();
    }
  }
  watchDoorAndPower();
  checkButton();
  updateBuzzer();
  if (millis() - lastSend >= SEND_EVERY_MS) sendReading();
  delay(10);
}
