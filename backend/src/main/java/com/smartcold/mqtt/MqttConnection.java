package com.smartcold.mqtt;

import java.nio.charset.StandardCharsets;

import com.smartcold.config.SmartColdProperties;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The connection to the MQTT broker. It connects at start-up and again whenever the connection is lost.
 * A message is confirmed to the broker only after it was handled, so nothing is lost if the database is down.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MqttConnection implements MqttCallback {

    public enum State { OFF, CONNECTED, DISCONNECTED }

    /** Published inside the backend after each successful connection. */
    public record Connected() {
    }

    private static final String[] TOPICS = {
        "smartcold/+/telemetry", "smartcold/+/event", "smartcold/+/status", "smartcold/+/config/ack"
    };
    private static final int QOS = 1;       // 1 = delivered at least once

    private final SmartColdProperties properties;
    private final MqttMessageHandler handler;
    private final ApplicationEventPublisher events;

    private MqttAsyncClient client;
    private boolean problemLogged;

    public State state() {
        if (properties.mqtt().password().isBlank()) {
            return State.OFF;
        }
        return client != null && client.isConnected() ? State.CONNECTED : State.DISCONNECTED;
    }

    @Scheduled(fixedDelay = 5000)
    void connectIfNeeded() {
        SmartColdProperties.Mqtt settings = properties.mqtt();
        if (state() == State.OFF) {
            if (!problemLogged) {
                log.warn("MQTT is off because it has no password yet. Run iot\\setup_iot.cmd once, then restart.");
                problemLogged = true;
            }
            return;
        }
        if (state() == State.CONNECTED) {
            return;
        }
        try {
            if (client == null) {
                client = new MqttAsyncClient(settings.url(), settings.clientId(), new MemoryPersistence());
                client.setCallback(this);
            }
            MqttConnectOptions options = new MqttConnectOptions();
            options.setUserName(settings.username());
            options.setPassword(settings.password().toCharArray());
            options.setCleanSession(false);          // the broker keeps messages while we are away
            options.setKeepAliveInterval(30);
            options.setConnectionTimeout(10);
            options.setMaxInflight(200);
            client.connect(options).waitForCompletion(12_000);
            int[] qos = new int[TOPICS.length];
            java.util.Arrays.fill(qos, QOS);
            client.subscribe(TOPICS, qos).waitForCompletion(12_000);
            log.info("Connected to the MQTT broker at {}", settings.url());
            problemLogged = false;
            events.publishEvent(new Connected());
        } catch (MqttException e) {
            if (!problemLogged) {
                log.warn("{} Trying again every 5 seconds.", explain(e));
                problemLogged = true;
            }
        }
    }

    /** Returns false when the message could not be handed to the broker. */
    public boolean publish(String topic, String json, boolean retained) {
        if (state() != State.CONNECTED) {
            return false;
        }
        try {
            client.publish(topic, json.getBytes(StandardCharsets.UTF_8), QOS, retained);
            return true;
        } catch (MqttException e) {
            log.warn("Could not send to {}: {}", topic, e.getMessage());
            return false;
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        // An exception here means "not confirmed": the broker sends the message again after reconnecting
        handler.handle(topic, new String(message.getPayload(), StandardCharsets.UTF_8), message.isRetained());
    }

    @Override
    public void connectionLost(Throwable cause) {
        log.warn("Lost the connection to the MQTT broker. Trying again every 5 seconds.");
        problemLogged = true;
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
        // nothing to do
    }

    @PreDestroy
    void close() {
        try {
            if (client != null && client.isConnected()) {
                client.disconnect(1000).waitForCompletion(2000);
            }
        } catch (MqttException e) {
            log.debug("MQTT did not close cleanly", e);
        }
    }

    private static String explain(MqttException e) {
        return switch (e.getReasonCode()) {
            case MqttException.REASON_CODE_FAILED_AUTHENTICATION, MqttException.REASON_CODE_NOT_AUTHORIZED ->
                    "The MQTT broker refused the user name or password. Run iot\\setup_iot.cmd, then restart both.";
            case MqttException.REASON_CODE_SERVER_CONNECT_ERROR ->
                    "The MQTT broker is not reachable. Start iot\\run_broker.cmd.";
            default -> "No connection to the MQTT broker (" + e.getMessage() + ").";
        };
    }
}
