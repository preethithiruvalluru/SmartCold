package com.smartcold.controller;

import java.time.Instant;
import java.util.List;

import com.smartcold.dto.ReadingDtos.*;
import com.smartcold.dto.UnitDtos.*;
import com.smartcold.mqtt.CoolingCommandService;
import com.smartcold.service.MaintenanceService;
import com.smartcold.service.ReadingService;
import com.smartcold.service.StorageUnitService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Storage units, their live status, control settings and history. */
@RestController
@RequestMapping("/api/storage-units")
@RequiredArgsConstructor
public class StorageUnitController {

    private final StorageUnitService units;
    private final ReadingService readings;
    private final MaintenanceService maintenance;
    private final CoolingCommandService coolingCommands;

    @GetMapping
    public List<UnitStatus> list() {
        return units.list();
    }

    /** Which cooling units behave differently than usual. */
    @GetMapping("/maintenance")
    public List<UnitHealth> maintenance() {
        return maintenance.list();
    }

    @GetMapping("/{id}")
    public UnitStatus get(@PathVariable Long id) {
        return units.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse create(@Valid @RequestBody UnitRequest request) {
        return units.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse update(@PathVariable Long id, @Valid @RequestBody UnitRequest request) {
        return units.update(id, request);
    }

    @PutMapping("/{id}/control-mode")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public UnitResponse controlMode(@PathVariable Long id, @Valid @RequestBody ControlModeRequest request) {
        return units.setControlMode(id, request);
    }

    /** Only in manual mode. Waits a few seconds for the answer of the device. */
    @PostMapping("/{id}/cooling-command")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public CoolingCommandResult coolingCommand(@PathVariable Long id,
                                               @Valid @RequestBody CoolingCommandRequest request) {
        return coolingCommands.send(id, request.action());
    }

    @GetMapping("/{id}/temperature")
    public List<TemperaturePoint> temperature(@PathVariable Long id,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "500") int limit, @RequestParam(required = false) Integer points) {
        return readings.unitTemperatures(id, from, to, limit, points);
    }

    @GetMapping("/{id}/humidity")
    public List<HumidityPoint> humidity(@PathVariable Long id,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "500") int limit, @RequestParam(required = false) Integer points) {
        return readings.unitHumidity(id, from, to, limit, points);
    }

    @GetMapping("/{id}/cooling-logs")
    public List<CoolingEvent> coolingLogs(@PathVariable Long id,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "200") int limit) {
        return readings.coolingEvents(id, from, to, limit);
    }
}
