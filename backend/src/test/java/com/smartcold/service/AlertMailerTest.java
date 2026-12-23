package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import com.smartcold.entity.Alert;
import com.smartcold.entity.StorageUnit;
import org.junit.jupiter.api.Test;

class AlertMailerTest {

    @Test
    void skipsTheSampleAddresses() {
        assertThat(AlertMailer.canReceive("admin@smartcold.example")).isFalse();
        assertThat(AlertMailer.canReceive("someone@example.com")).isFalse();
        assertThat(AlertMailer.canReceive("")).isFalse();
        assertThat(AlertMailer.canReceive("person@college.edu")).isTrue();
    }

    @Test
    void writesOneClearEmailForSeveralAlerts() {
        StorageUnit unit = new StorageUnit();
        unit.setCode("BOX-01");
        unit.setName("Demo box");
        List<Alert> group = List.of(alert(Alert.Type.DOOR_OPEN, Alert.Severity.WARNING, null, null),
                alert(Alert.Type.HIGH_TEMPERATURE, Alert.Severity.CRITICAL, "9.40", "8.00"));
        assertThat(AlertMailer.subject(unit, group))
                .isEqualTo("[SmartCold] CRITICAL: High temperature at BOX-01 and 1 more");
        String text = AlertMailer.text(unit, group, true, ZoneId.of("Asia/Kolkata"), "http://localhost:5173");
        assertThat(text).contains("SIMULATED", "Value: 9.4, limit: 8", "23 Dec 2026, 3:45 PM", "What to do: Act");
    }

    private static Alert alert(Alert.Type type, Alert.Severity severity, String value, String limit) {
        Alert alert = new Alert();
        alert.setAlertType(type);
        alert.setSeverity(severity);
        alert.setDescription("Something happened");
        alert.setRecommendedAction("Act");
        alert.setTriggerValue(value == null ? null : new BigDecimal(value));
        alert.setLimitValue(limit == null ? null : new BigDecimal(limit));
        alert.setOpenedAt(Instant.parse("2026-12-23T10:15:00Z"));
        return alert;
    }
}
