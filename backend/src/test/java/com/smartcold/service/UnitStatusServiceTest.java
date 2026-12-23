package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;

import com.smartcold.dto.UnitDtos.Level;
import com.smartcold.entity.DeviceStatus;
import com.smartcold.entity.StorageUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Colour rules for a 2 to 8 C unit with a 1 C warning margin. */
class UnitStatusServiceTest {

    @ParameterizedTest
    @CsvSource({"5.0,NORMAL", "3.0,NORMAL", "7.0,NORMAL", "7.1,WARNING", "2.9,WARNING",
            "8.0,WARNING", "8.1,CRITICAL", "2.0,WARNING", "1.9,CRITICAL"})
    void temperatureDecidesTheColour(BigDecimal temperature, Level expected) {
        assertThat(judge(temperature, null, null, false)).isEqualTo(expected);
    }

    @Test
    void failedSensorIsCriticalEvenWithoutATemperature() {
        DeviceStatus status = new DeviceStatus();
        status.setSensorOk(false);
        assertThat(judge(null, null, status, false)).isEqualTo(Level.CRITICAL);
    }

    @Test
    void coolingFailureIsCritical() {
        assertThat(judge(new BigDecimal("5"), null, null, true)).isEqualTo(Level.CRITICAL);
    }

    @Test
    void wrongHumidityIsAWarning() {
        assertThat(judge(new BigDecimal("5"), new BigDecimal("80"), null, false)).isEqualTo(Level.WARNING);
    }

    @Test
    void noReadingMeansNoData() {
        assertThat(judge(null, null, null, false)).isEqualTo(Level.NO_DATA);
    }

    private static Level judge(BigDecimal temperature, BigDecimal humidity, DeviceStatus status, boolean failed) {
        StorageUnit unit = new StorageUnit();
        unit.setMinTempC(new BigDecimal("2"));
        unit.setMaxTempC(new BigDecimal("8"));
        unit.setWarningMarginC(new BigDecimal("1"));
        unit.setMinHumidityPct(new BigDecimal("30"));
        unit.setMaxHumidityPct(new BigDecimal("60"));
        return UnitStatusService.judge(unit, temperature, humidity, status, failed, new ArrayList<>());
    }
}
