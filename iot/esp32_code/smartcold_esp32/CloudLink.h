// Wi-Fi, MQTT, clock and offline storage. Runs in its own task on the second processor core,
// so a slow or missing network can never stop the temperature control.
#pragma once
#include <ArduinoJson.h>
#include <MQTT.h>
#include <NetworkClientSecure.h>
#include <WiFi.h>
#include <deque>
#include <vector>

#include "OfflineStore.h"
#include "Records.h"
#include "config.h"
#include "secrets.h"

// What the server tells the board
struct ServerMessage {
  bool isCommand = false;
  Limits limits;
  Mode mode = Mode::AUTO;
  uint32_t configVersion = 0;
  bool coolingOn = false;
  char requestId[20] = "";
  uint32_t expiresAt = 0;
};

class CloudLink {
 public:
  // outbox: from the control to the network. inbox: from the network to the control.
  void begin(QueueHandle_t outboxQueue, QueueHandle_t inboxQueue) {
    outbox = outboxQueue;
    inbox = inboxQueue;
    self = this;
    pinMode(PIN_LED, OUTPUT);
    if (!store.begin()) Serial.println("Warning: the offline memory does not work");

    WiFi.mode(WIFI_STA);
    WiFi.begin(WIFI_NAME, WIFI_PASSWORD);
    configTime(0, 0, "pool.ntp.org", "time.google.com");  // UTC

    if (MQTT_USE_TLS) secureClient.useBuiltinCACertBundle();
    NetworkClient &network = MQTT_USE_TLS ? secureClient : plainClient;
    network.setConnectionTimeout(5000);
    mqtt.begin(MQTT_HOST, MQTT_PORT, network);
    mqtt.setOptions(15, true, 5000);  // sign of life every 15 s, no old commands, wait at most 5 s
    mqtt.setWill(topic("status").c_str(), "{\"online\":false}", true, 1);  // sent by the broker if we disappear
    mqtt.onMessage(receive);
  }

  // Called again and again
  void step() {
    Record record;
    while (xQueueReceive(outbox, &record, 0) == pdTRUE) waiting.push_back(record);

    mqtt.loop();
    if (mqtt.connected()) {
      sendWaiting();
      if (waiting.empty() && mqtt.connected()) {
        store.upload(5, [this](const Record &r) { return send(r); });
      }
      sendRefusal();
    } else {
      if (wasConnected) {
        wasConnected = false;
        Serial.println("Connection lost. The control goes on, readings are stored.");
      }
      keepWaiting();
      connect();
    }
    digitalWrite(PIN_LED, mqtt.connected() ? HIGH : (millis() / 500) % 2);  // on = connected, blinking = not
  }

 private:
  static const size_t STORE_TOGETHER = 12;     // readings: write once a minute, that is gentle to the memory
  static const size_t MOST_WAITING = 300;      // only used while the clock is not set

  static String topic(const char *name) { return String("smartcold/") + DEVICE_ID + "/" + name; }

  bool send(const Record &r) { return mqtt.publish(topic(topicOf(r)), toJson(r), false, 1); }

  void sendWaiting() {
    while (!waiting.empty()) {
      Record &r = waiting.front();
      if (r.time == 0 && clockIsSet()) r.time = time(nullptr) - (uptimeSeconds() - r.uptime);
      if (!send(r)) return;  // it stays in the list and is sent after reconnecting
      waiting.pop_front();
    }
  }

  // No connection: move readings from the working memory to the flash memory
  void keepWaiting() {
    for (auto r = waiting.begin(); r != waiting.end();) r = r->worthStoring() ? r + 1 : waiting.erase(r);
    // A cooling switch is saved at once, so a power cut cannot delete it. Readings wait for each other.
    bool important = false;
    for (const Record &r : waiting) important |= r.kind == Kind::COOLING;
    if (clockIsSet() && (important || waiting.size() >= STORE_TOGETHER)) {
      std::vector<Record> batch(waiting.begin(), waiting.end());
      for (Record &r : batch) {
        if (r.time == 0) r.time = time(nullptr) - (uptimeSeconds() - r.uptime);
      }
      if (store.add(batch)) waiting.clear();
    }
    while (waiting.size() > MOST_WAITING) waiting.pop_front();
  }

  void connect() {
    if (tried && millis() - lastTry < 5000) return;
    tried = true;
    lastTry = millis();
    if (WiFi.status() != WL_CONNECTED) {
      if (++wifiTries % 4 == 0) {  // every 20 seconds start again from the beginning
        WiFi.disconnect();
        WiFi.begin(WIFI_NAME, WIFI_PASSWORD);
        Serial.printf("Searching for the Wi-Fi %s\n", WIFI_NAME);
      }
      return;
    }
    if (!mqtt.connect(DEVICE_ID, MQTT_USER, MQTT_PASSWORD)) {
      Serial.printf("Wi-Fi works, but no connection to the broker %s:%d (error %d, answer %d)\n", MQTT_HOST, MQTT_PORT,
                    (int)mqtt.lastError(), (int)mqtt.returnCode());
      return;
    }
    wasConnected = true;
    Serial.printf("Connected. Address of this board: %s\n", WiFi.localIP().toString().c_str());
    mqtt.publish(topic("status"), String("{\"online\":true,\"firmwareVersion\":\"") + FIRMWARE_VERSION + "\"}", true, 1);
    mqtt.subscribe(topic("config"), 1);
    mqtt.subscribe(topic("command"), 1);
  }

  // ---- Messages from the server. Nothing may be sent inside this function. ----
  static void receive(String &topicName, String &payload) { self->handle(topicName, payload); }

  void handle(const String &topicName, const String &payload) {
    JsonDocument doc;
    if (deserializeJson(doc, payload)) return;
    ServerMessage m;
    if (topicName.endsWith("/command")) {
      const char *id = doc["requestId"] | "";
      const char *action = doc["action"] | "";
      if (!id[0] || strlen(id) >= sizeof m.requestId || (strcmp(action, "ON") != 0 && strcmp(action, "OFF") != 0)) return;
      m.isCommand = true;
      m.coolingOn = strcmp(action, "ON") == 0;
      m.expiresAt = doc["expiresAt"] | 0u;
      strlcpy(m.requestId, id, sizeof m.requestId);
    } else {
      m.configVersion = doc["configVersion"] | 0u;
      m.mode = strcmp(doc["mode"] | "AUTO", "MANUAL") == 0 ? Mode::MANUAL : Mode::AUTO;
      m.limits.minTempC = doc["minTempC"] | NAN;  // NAN = missing, and then problem() refuses the settings
      m.limits.maxTempC = doc["maxTempC"] | NAN;
      m.limits.targetTempC = doc["targetTempC"] | NAN;
      m.limits.coolOnTempC = doc["coolOnTempC"] | NAN;
      m.limits.coolOffTempC = doc["coolOffTempC"] | NAN;
      m.limits.minOnSeconds = doc["minOnSeconds"] | UINT32_MAX;
      m.limits.minOffSeconds = doc["minOffSeconds"] | UINT32_MAX;
      m.limits.recoveryTimeoutSeconds = doc["recoveryTimeoutSeconds"] | 0u;
      m.limits.doorOpenAlertSeconds = doc["doorOpenAlertSeconds"] | 0u;
      refusal = m.limits.problem();
      if (refusal) {
        refusedVersion = m.configVersion;
        return;
      }
    }
    xQueueSend(inbox, &m, 0);
  }

  void sendRefusal() {
    if (!refusal) return;
    JsonDocument doc;
    doc["configVersion"] = refusedVersion;
    doc["applied"] = false;
    doc["problem"] = refusal;
    String json;
    serializeJson(doc, json);
    if (mqtt.publish(topic("config/ack"), json, false, 1)) refusal = nullptr;
  }

  static CloudLink *self;
  QueueHandle_t outbox = nullptr;
  QueueHandle_t inbox = nullptr;
  NetworkClient plainClient;
  NetworkClientSecure secureClient;
  MQTTClient mqtt{1024};
  OfflineStore store;
  std::deque<Record> waiting;
  const char *refusal = nullptr;
  uint32_t refusedVersion = 0;
  uint32_t lastTry = 0;
  uint32_t wifiTries = 0;
  bool tried = false;
  bool wasConnected = false;
};

CloudLink *CloudLink::self = nullptr;
