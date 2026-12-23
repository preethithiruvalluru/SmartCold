package com.smartcold.controller;

import com.smartcold.dto.TelemetryDtos.TelemetryRequest;
import com.smartcold.dto.TelemetryDtos.TelemetryResult;
import com.smartcold.entity.ReadingSource;
import com.smartcold.service.TelemetryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * For testing without hardware. Data sent here is always stored as SIMULATED,
 * so it can never be mistaken for a real measurement.
 */
@RestController
@RequestMapping("/api/telemetry")
@RequiredArgsConstructor
public class TelemetryController {

    private final TelemetryService telemetry;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public TelemetryResult receive(@Valid @RequestBody TelemetryRequest message) {
        return telemetry.ingest(message, ReadingSource.SIMULATED, true);
    }
}
