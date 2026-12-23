package com.smartcold.mqtt;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.smartcold.dto.MqttDtos.ConfigMessage;
import com.smartcold.entity.Device;
import com.smartcold.repository.DeviceRepository;
import com.smartcold.service.UnitSettingsChanged;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends temperature limits and mode to the devices. The messages are "retained":
 * the broker keeps the newest one, so a device that was offline receives it as soon as it is back.
 */
@Component
@RequiredArgsConstructor
public class DeviceSettingsPublisher {

    private static final int REPEAT_AFTER_SECONDS = 30;

    private final MqttConnection mqtt;
    private final DeviceRepository devices;
    private final JsonMapper json;
    private final Map<Long, Instant> lastSent = new ConcurrentHashMap<>();

    /** After every connection, so the broker always has the newest settings. */
    @EventListener
    @Transactional(readOnly = true)
    public void sendAll(MqttConnection.Connected event) {
        devices.findAllBy().forEach(this::send);
    }

    /** Runs only after the change was really saved in the database. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void sendOne(UnitSettingsChanged event) {
        Instant last = lastSent.get(event.unitId());
        if (event.reminder() && last != null && last.isAfter(Instant.now().minusSeconds(REPEAT_AFTER_SECONDS))) {
            return;
        }
        devices.findByStorageUnitId(event.unitId()).ifPresent(this::send);
    }

    private void send(Device device) {
        if (!device.isActive()) {
            return;
        }
        String message = json.writeValueAsString(ConfigMessage.from(device.getStorageUnit()));
        if (mqtt.publish("smartcold/" + device.getDeviceUid() + "/config", message, true)) {
            lastSent.put(device.getStorageUnit().getId(), Instant.now());
        }
    }
}
