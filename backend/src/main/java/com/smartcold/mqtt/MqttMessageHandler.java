package com.smartcold.mqtt;

import java.time.Instant;
import java.util.Set;

import com.smartcold.dto.MqttDtos.*;
import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.entity.ReadingSource;
import com.smartcold.exception.ApiException;
import com.smartcold.service.DeviceMessageService;
import com.smartcold.service.TelemetryService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Checks each message from a device and passes it to the right service. */
@Component
@RequiredArgsConstructor
@Slf4j
public class MqttMessageHandler {

    private static final int MAX_LENGTH = 4000;

    private final JsonMapper json;
    private final Validator validator;
    private final TelemetryService telemetry;
    private final DeviceMessageService deviceMessages;
    private final PendingCommands pendingCommands;

    /**
     * A wrong message is logged and dropped. Only when the database is not reachable the exception goes out,
     * and the broker then keeps the message and sends it again.
     */
    void handle(String topic, String payload, boolean retained) {
        for (int attempt = 1; ; attempt++) {
            try {
                route(topic, payload, retained);
                return;
            } catch (ApiException | JacksonException | IllegalArgumentException e) {
                log.warn("Ignored a message on {}: {}", topic, firstLine(e));
                return;
            } catch (CannotCreateTransactionException | DataAccessResourceFailureException e) {
                log.error("The database is not reachable. The broker keeps the message on {}.", topic);
                throw e;
            } catch (ConcurrencyFailureException | DataIntegrityViolationException e) {
                // Two parts of the program changed the same row at the same moment. The next try sees the result.
                if (attempt == 3) {
                    log.error("Could not save a message on {}: {}", topic, firstLine(e));
                    return;
                }
            } catch (RuntimeException e) {
                log.error("Could not handle a message on {}", topic, e);
                return;
            }
        }
    }

    private void route(String topic, String payload, boolean retained) {
        String[] parts = topic.split("/", 3);       // smartcold / device / kind
        if (parts.length != 3 || payload.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("unexpected topic or message too long");
        }
        String deviceUid = parts[1];
        if (!(json.readTree(payload) instanceof ObjectNode message)) {
            throw new IllegalArgumentException("not a JSON object");
        }
        switch (parts[2]) {
            case "telemetry" -> reading(deviceUid, message);
            case "event" -> event(deviceUid, message);
            case "status" -> deviceMessages.connection(deviceUid, read(message, StatusMessage.class), retained);
            case "config/ack" -> deviceMessages.settingsAnswer(deviceUid, read(message, ConfigAckMessage.class));
            default -> throw new IllegalArgumentException("unknown topic");
        }
    }

    private void reading(String deviceUid, ObjectNode message) {
        addTime(message, Instant.now());
        TelemetryRequest reading = read(message, TelemetryRequest.class);
        if (!deviceUid.equals(reading.deviceId())) {
            throw new IllegalArgumentException("the topic belongs to another device");
        }
        telemetry.ingest(reading, source(deviceUid, message), false);
    }

    private void event(String deviceUid, ObjectNode message) {
        switch (message.path("type").asString("")) {
            case "COOLING" -> {
                addTime(message, Instant.now());
                CoolingEventMessage event = read(message, CoolingEventMessage.class);
                deviceMessages.coolingSwitched(deviceUid, event, source(deviceUid, message),
                        pendingCommands.userOf(deviceUid, event.requestId()));
            }
            case "COMMAND_RESULT" ->
                    pendingCommands.answered(deviceUid, read(message, CommandResultMessage.class));
            default -> throw new IllegalArgumentException("unknown event type");
        }
    }

    private ReadingSource source(String deviceUid, JsonNode message) {
        return trustedSource(deviceMessages.registeredSource(deviceUid), message.path("source").asString(""));
    }

    /** HARDWARE only if the device is registered as hardware AND the message says so. */
    static ReadingSource trustedSource(ReadingSource registered, String claimed) {
        return registered == ReadingSource.HARDWARE && "HARDWARE".equals(claimed)
                ? ReadingSource.HARDWARE : ReadingSource.SIMULATED;
    }

    /** A device that does not know the time yet sends "ageSeconds" (how long ago) and no "recordedAt". */
    static void addTime(ObjectNode message, Instant now) {
        if (message.path("recordedAt").isNull() || message.path("recordedAt").isMissingNode()) {
            long age = Math.clamp(message.path("ageSeconds").asLong(0), 0, 86_400);
            message.put("recordedAt", now.minusSeconds(age).toString());
        }
    }

    private <T> T read(JsonNode message, Class<T> type) {
        T value = json.treeToValue(message, type);
        Set<ConstraintViolation<T>> problems = validator.validate(value);
        if (!problems.isEmpty()) {
            ConstraintViolation<T> first = problems.iterator().next();
            throw new IllegalArgumentException(first.getPropertyPath() + " " + first.getMessage());
        }
        return value;
    }

    private static String firstLine(Exception e) {
        return String.valueOf(e.getMessage()).lines().findFirst().orElse("");
    }
}
