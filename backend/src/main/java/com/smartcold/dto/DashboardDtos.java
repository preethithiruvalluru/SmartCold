package com.smartcold.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record Dashboard(Instant generatedAt, int totalShipments, int activeShipments, int totalUnits,
                            int normalUnits, int warningUnits, int criticalUnits, int noDataUnits,
                            int coolingOnUnits, int totalDevices, int devicesOnline, BigDecimal averageTemperatureC,
                            BigDecimal averageHumidityPct, int openAlerts, int criticalAlerts, int openViolations,
                            Map<String, Integer> riskSummary, boolean riskIsDemo,
                            List<UnitDtos.UnitStatus> units, List<AlertDtos.AlertResponse> recentAlerts) {
    }
}
