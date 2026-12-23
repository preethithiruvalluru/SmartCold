package com.smartcold.chatbot;

import java.util.List;
import java.util.Locale;

import com.smartcold.dto.AlertDtos.AlertResponse;
import com.smartcold.dto.UnitDtos.UnitStatus;
import com.smartcold.entity.Alert;
import com.smartcold.entity.ReadingSource;
import com.smartcold.service.AlertService;
import com.smartcold.service.StorageUnitService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A plain list of the live values. The chat window shows it when Claude cannot be reached. */
@Component
@RequiredArgsConstructor
class LiveSituation {

    private static final int MOST_ALERTS = 5;

    private final StorageUnitService units;
    private final AlertService alerts;

    String text() {
        return text(units.list(), alerts.list(Alert.Status.OPEN, null, 100));
    }

    static String text(List<UnitStatus> units, List<AlertResponse> open) {
        if (units.isEmpty()) {
            return "No storage unit is assigned to you yet. An administrator can do this on the page Users.";
        }
        StringBuilder text = new StringBuilder("**Storage units now**\n");
        boolean notReal = false;
        for (UnitStatus unit : units) {
            text.append("- **").append(unit.unit().code()).append("**: ")
                    .append(unit.temperatureC() == null ? "no temperature value"
                            : String.format(Locale.ROOT, "%.1f °C", unit.temperatureC()))
                    .append(" (allowed ").append(unit.unit().minTempC().stripTrailingZeros().toPlainString())
                    .append(" to ").append(unit.unit().maxTempC().stripTrailingZeros().toPlainString())
                    .append(" °C), cooling ")
                    .append(unit.coolingOn() == null ? "unknown" : unit.coolingOn() ? "ON" : "OFF");
            if (!"ONLINE".equals(unit.connectivity())) {
                text.append(", device offline");
            }
            if (!unit.reasons().isEmpty()) {
                text.append(". ").append(String.join(". ", unit.reasons()));
            }
            text.append("\n");
            notReal |= unit.readingSource() != null && unit.readingSource() != ReadingSource.HARDWARE;
        }
        // Critical alerts first, so a dangerous one is never hidden behind warnings
        List<AlertResponse> sorted = open.stream()
                .sorted(java.util.Comparator.comparing(AlertResponse::severity).reversed()).toList();
        text.append("\n**Open alerts: ").append(open.size()).append("**\n");
        sorted.stream().limit(MOST_ALERTS).forEach(a -> text.append("- ").append(a.description()).append(" ")
                .append(a.recommendedAction()).append("\n"));
        if (open.size() > MOST_ALERTS) {
            text.append("- More on the page Alerts.\n");
        }
        if (notReal) {
            text.append("\nThese values are simulated or sample data, not real measurements.");
        }
        return text.toString().strip();
    }
}
