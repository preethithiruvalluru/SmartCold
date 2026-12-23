package com.smartcold.service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.smartcold.dto.DeviceDtos.*;
import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.DeviceRepository;
import com.smartcold.repository.DeviceStatusRepository;
import com.smartcold.repository.SensorRepository;
import com.smartcold.repository.StorageUnitRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ESP32 boards (real or simulated) and their sensors. */
@Service
@RequiredArgsConstructor
@Transactional
public class DeviceService {

    private final DeviceRepository devices;
    private final SensorRepository sensors;
    private final DeviceStatusRepository statuses;
    private final StorageUnitRepository units;
    private final AccessService access;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public List<DeviceResponse> list() {
        Set<Long> allowed = access.unitIds();
        return devices.findByStorageUnitIdInOrderById(allowed).stream()
                .sorted(Comparator.comparing(Device::getId)).map(this::toResponse).toList();
    }

    public DeviceResponse create(DeviceRequest request) {
        if (devices.existsByDeviceUidIgnoreCase(request.deviceUid())) {
            throw ApiException.conflict("This device ID is already registered");
        }
        if (request.sourceType() == ReadingSource.SAMPLE) {
            throw ApiException.badRequest("A device is either HARDWARE or SIMULATED");
        }
        Device device = new Device();
        device.setDeviceUid(request.deviceUid());
        device.setStorageUnit(freeUnit(request.storageUnitId(), null));
        device.setSourceType(request.sourceType());
        device.setFirmwareVersion(request.firmwareVersion());
        devices.save(device);
        request.sensors().stream().distinct().forEach(type -> {
            Sensor sensor = new Sensor();
            sensor.setDevice(device);
            sensor.setSensorType(type);
            sensor.setModel(defaultModel(type));
            sensors.save(sensor);
        });
        DeviceStatus status = new DeviceStatus();
        status.setDeviceId(device.getId());
        statuses.save(status);
        events.publishEvent(new UnitSettingsChanged(device.getStorageUnit().getId(), false));
        return toResponse(device);
    }

    public DeviceResponse update(Long id, DeviceUpdateRequest request) {
        Device device = devices.findById(id).orElseThrow(() -> ApiException.notFound("Device not found"));
        device.setStorageUnit(freeUnit(request.storageUnitId(), id));
        device.setFirmwareVersion(request.firmwareVersion());
        device.setActive(request.active());
        events.publishEvent(new UnitSettingsChanged(device.getStorageUnit().getId(), false));
        return toResponse(device);
    }

    public SensorResponse setSensorStatus(Long sensorId, SensorStatusRequest request) {
        Sensor sensor = sensors.findById(sensorId).orElseThrow(() -> ApiException.notFound("Sensor not found"));
        sensor.setStatus(request.status());
        return SensorResponse.from(sensor);
    }

    /** One device per storage unit. */
    private StorageUnit freeUnit(Long unitId, Long ownDeviceId) {
        StorageUnit unit = units.findById(unitId)
                .orElseThrow(() -> ApiException.badRequest("The storage unit does not exist"));
        devices.findByStorageUnitId(unitId)
                .filter(other -> !other.getId().equals(ownDeviceId))
                .ifPresent(other -> {
                    throw ApiException.conflict("This storage unit already has device " + other.getDeviceUid());
                });
        return unit;
    }

    private DeviceResponse toResponse(Device d) {
        DeviceStatus status = statuses.findByDeviceId(d.getId()).orElse(null);
        return new DeviceResponse(d.getId(), d.getDeviceUid(), d.getStorageUnit().getId(),
                d.getStorageUnit().getCode(), d.getSourceType(), d.getFirmwareVersion(), d.isActive(),
                status == null ? "OFFLINE" : status.getConnectivity().name(),
                status == null ? null : status.getLastSeenAt(),
                sensors.findByDeviceIdOrderById(d.getId()).stream().map(SensorResponse::from).toList());
    }

    private static String defaultModel(Sensor.Type type) {
        return switch (type) {
            case TEMPERATURE -> "DS18B20";
            case HUMIDITY -> "DHT22";
            case DOOR -> "Reed switch";
            case GPS -> "NEO-6M";
        };
    }
}
