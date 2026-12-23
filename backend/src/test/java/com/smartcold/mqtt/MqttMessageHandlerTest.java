package com.smartcold.mqtt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Instant;

import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.entity.ReadingSource;
import com.smartcold.service.DeviceMessageService;
import com.smartcold.service.TelemetryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.CannotCreateTransactionException;
import tools.jackson.databind.json.JsonMapper;

/** Messages come from outside, so wrong ones must never stop the backend or be saved. */
class MqttMessageHandlerTest {

    private static final String TOPIC = "smartcold/ESP32-001/telemetry";
    private static final String READING = """
            {"messageId":"m1","deviceId":"ESP32-001","source":"HARDWARE","recordedAt":"2026-12-23T10:15:00Z",
             "temperatureC":5.4,"humidityPct":62.0,"doorOpen":false,"coolingOn":true,"mode":"AUTO",
             "mainsPower":true,"sensorOk":true,"configVersion":3}
            """;

    private final TelemetryService telemetry = mock();
    private final DeviceMessageService deviceMessages = mock();
    private final MqttMessageHandler handler = new MqttMessageHandler(JsonMapper.builder().build(),
            Validation.buildDefaultValidatorFactory().getValidator(), telemetry, deviceMessages,
            new PendingCommands());

    @BeforeEach
    void registerDevice() {
        when(deviceMessages.registeredSource("ESP32-001")).thenReturn(ReadingSource.HARDWARE);
    }

    @Test
    void savesAReading() {
        handler.handle(TOPIC, READING, false);
        ArgumentCaptor<TelemetryRequest> saved = ArgumentCaptor.captor();
        verify(telemetry).ingest(saved.capture(), eq(ReadingSource.HARDWARE), eq(false));
        assertThat(saved.getValue().temperatureC()).isEqualByComparingTo("5.4");
        assertThat(saved.getValue().configVersion()).isEqualTo(3);
        assertThat(saved.getValue().recordedAt()).isEqualTo("2026-12-23T10:15:00Z");
    }

    @Test
    void neverCallsSimulatedDataReal() {
        assertThat(MqttMessageHandler.trustedSource(ReadingSource.HARDWARE, "HARDWARE"))
                .isEqualTo(ReadingSource.HARDWARE);
        assertThat(MqttMessageHandler.trustedSource(ReadingSource.HARDWARE, "SIMULATED"))
                .isEqualTo(ReadingSource.SIMULATED);
        assertThat(MqttMessageHandler.trustedSource(ReadingSource.SIMULATED, "HARDWARE"))
                .isEqualTo(ReadingSource.SIMULATED);
    }

    @Test
    void usesTheServerTimeWhenTheDeviceHasNoClock() {
        handler.handle(TOPIC, READING.replace("\"recordedAt\":\"2026-12-23T10:15:00Z\"", "\"ageSeconds\":40"), false);
        ArgumentCaptor<TelemetryRequest> saved = ArgumentCaptor.captor();
        verify(telemetry).ingest(saved.capture(), any(), eq(false));
        assertThat(saved.getValue().recordedAt())
                .isBetween(Instant.now().minusSeconds(50), Instant.now().minusSeconds(39));
    }

    @Test
    void ignoresWrongMessages() {
        handler.handle(TOPIC, "not json", false);
        handler.handle(TOPIC, "[1,2]", false);
        handler.handle(TOPIC, "{}", false);
        handler.handle(TOPIC, READING.replace("62.0", "130"), false);
        handler.handle(TOPIC, READING.replace("AUTO", "TURBO"), false);
        handler.handle("smartcold/SIM-001/telemetry", READING, false);      // someone else's topic
        handler.handle("smartcold/ESP32-001/other", READING, false);
        verifyNoInteractions(telemetry);
    }

    @Test
    void asksTheBrokerToKeepTheMessageWhenTheDatabaseIsDown() {
        when(telemetry.ingest(any(), any(), eq(false))).thenThrow(new CannotCreateTransactionException("down"));
        assertThatThrownBy(() -> handler.handle(TOPIC, READING, false))
                .isInstanceOf(CannotCreateTransactionException.class);
    }

    @Test
    void triesAgainWhenTwoChangesMeet() {
        when(telemetry.ingest(any(), any(), eq(false)))
                .thenThrow(new DataIntegrityViolationException("duplicate")).thenReturn(null);
        handler.handle(TOPIC, READING, false);
        verify(telemetry, times(2)).ingest(any(), any(), eq(false));
    }
}
