package com.smartcold.mqtt;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.smartcold.dto.MqttDtos.CommandMessage;
import com.smartcold.dto.MqttDtos.CommandResultMessage;
import com.smartcold.dto.UnitDtos.CoolingCommandResult;
import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.DeviceRepository;
import com.smartcold.repository.DeviceStatusRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Manual cooling ON or OFF. The server only asks. The device checks its own safety rules and
 * answers yes or no, and the user sees that answer.
 */
@Service
@RequiredArgsConstructor
public class CoolingCommandService {

    private static final int ANSWER_SECONDS = 8;

    private final AccessService access;
    private final DeviceRepository devices;
    private final DeviceStatusRepository statuses;
    private final MqttConnection mqtt;
    private final PendingCommands pending;
    private final JsonMapper json;

    public CoolingCommandResult send(Long unitId, CoolingLog.Action action) {
        StorageUnit unit = access.requireUnit(unitId);
        if (unit.getControlMode() != ControlMode.MANUAL) {
            throw ApiException.conflict("Change to manual mode first");
        }
        Device device = devices.findByStorageUnitId(unitId).filter(Device::isActive)
                .orElseThrow(() -> ApiException.conflict("This storage unit has no device in use"));
        if (mqtt.state() != MqttConnection.State.CONNECTED) {
            throw ApiException.unavailable("The backend is not connected to the MQTT broker");
        }
        boolean online = statuses.findByDeviceId(device.getId())
                .filter(s -> s.getConnectivity() == DeviceStatus.Connectivity.ONLINE).isPresent();
        if (!online) {
            throw ApiException.conflict("The device is offline, so it cannot receive a command");
        }

        String requestId = UUID.randomUUID().toString().substring(0, 18);
        CompletableFuture<CommandResultMessage> answer =
                pending.add(requestId, device.getDeviceUid(), access.currentUserId());
        // The device ignores the command after this time, so it can never act on an old click
        long expiresAt = Instant.now().getEpochSecond() + ANSWER_SECONDS + 2;
        if (!mqtt.publish("smartcold/" + device.getDeviceUid() + "/command",
                json.writeValueAsString(new CommandMessage(requestId, action, expiresAt)), false)) {
            throw ApiException.unavailable("The command could not be sent. Try again.");
        }
        try {
            CommandResultMessage result = answer.get(ANSWER_SECONDS, TimeUnit.SECONDS);
            return new CoolingCommandResult(result.accepted(), explain(result, action));
        } catch (TimeoutException e) {
            throw ApiException.unavailable(
                    "The device did not answer. Check the cooling status before you try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.unavailable("The backend is stopping");
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    static String explain(CommandResultMessage result, CoolingLog.Action action) {
        if (result.accepted()) {
            return "The device accepted. Cooling is " + action + ".";
        }
        return switch (String.valueOf(result.reason())) {
            case "TOO_COLD" -> "Refused: the temperature is at or below the lowest limit.";
            case "SENSOR_FAILED" -> "Refused: the temperature sensor has failed, so the device is in safe mode.";
            case "MIN_OFF_TIME" -> "Refused: the cooling must rest between two starts. Try again in "
                    + (result.waitSeconds() == null ? "a few" : result.waitSeconds()) + " seconds.";
            case "NOT_IN_MANUAL_MODE" -> "Refused: the device is not in manual mode.";
            case "EXPIRED" -> "Refused: the command arrived too late. Try again.";
            default -> "The device refused the command.";
        };
    }
}
