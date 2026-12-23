package com.smartcold.dto;

import java.time.Instant;
import java.util.List;

import com.smartcold.entity.ReadingSource;
import com.smartcold.entity.Sensor;
import jakarta.validation.constraints.*;

public final class DeviceDtos {

    private DeviceDtos() {
    }

    public record DeviceRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{3,40}",
                    message = "use 3 to 40 letters, digits, - or _") String deviceUid,
            @NotNull Long storageUnitId,
            @NotNull ReadingSource sourceType,
            @Size(max = 20) String firmwareVersion,
            @NotEmpty List<Sensor.Type> sensors) {
    }

    public record DeviceUpdateRequest(
            @NotNull Long storageUnitId,
            @Size(max = 20) String firmwareVersion,
            @NotNull Boolean active) {
    }

    public record SensorStatusRequest(@NotNull Sensor.Status status) {
    }

    public record SensorResponse(Long id, Sensor.Type type, String model, String label, Sensor.Status status) {
        public static SensorResponse from(Sensor s) {
            return new SensorResponse(s.getId(), s.getSensorType(), s.getModel(), s.getLabel(), s.getStatus());
        }
    }

    public record DeviceResponse(Long id, String deviceUid, Long storageUnitId, String storageUnitCode,
                                 ReadingSource sourceType, String firmwareVersion, boolean active,
                                 String connectivity, Instant lastSeenAt, List<SensorResponse> sensors) {
    }
}
