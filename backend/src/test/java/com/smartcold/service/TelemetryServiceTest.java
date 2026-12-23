package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.entity.ControlMode;
import org.junit.jupiter.api.Test;

/** The DS18B20 sensor reports -127 (not connected) and 85 (not ready). These are not temperatures. */
class TelemetryServiceTest {

    @Test
    void keepsARealTemperature() {
        assertThat(usable("5.238", true)).isEqualByComparingTo("5.24");
        assertThat(usable("-22.4", true)).isEqualByComparingTo("-22.40");
    }

    @Test
    void rejectsSensorErrorValues() {
        assertThat(usable("-127", true)).isNull();
        assertThat(usable("85", true)).isNull();
    }

    @Test
    void rejectsAnyValueWhenTheDeviceReportsAFault() {
        assertThat(usable("5", false)).isNull();
        assertThat(usable(null, true)).isNull();
    }

    private static BigDecimal usable(String value, boolean sensorOk) {
        return TelemetryService.usableTemperature(new TelemetryRequest("m", "d", Instant.now(),
                value == null ? null : new BigDecimal(value), null, false, false, ControlMode.AUTO, true, sensorOk,
                null, null));
    }
}
