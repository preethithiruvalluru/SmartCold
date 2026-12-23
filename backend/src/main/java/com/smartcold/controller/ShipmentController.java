package com.smartcold.controller;

import java.time.Instant;
import java.util.List;

import com.smartcold.dto.ReadingDtos.*;
import com.smartcold.dto.ShipmentDtos.*;
import com.smartcold.entity.Shipment;
import com.smartcold.service.ReadingService;
import com.smartcold.service.ShipmentService;
import com.smartcold.service.SpoilageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Shipments, with their temperature history, GPS route and risk predictions. */
@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
public class ShipmentController {

    private final ShipmentService shipments;
    private final ReadingService readings;
    private final SpoilageService spoilage;

    @GetMapping
    public List<ShipmentResponse> list(@RequestParam(required = false) Shipment.Status status) {
        return shipments.list(status);
    }

    /** Active shipments with their latest position, for the map. */
    @GetMapping("/locations")
    public List<ShipmentLocation> locations() {
        return shipments.locations();
    }

    @GetMapping("/{id}")
    public ShipmentResponse get(@PathVariable Long id) {
        return shipments.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ShipmentResponse create(@Valid @RequestBody ShipmentRequest request) {
        return shipments.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ShipmentResponse update(@PathVariable Long id, @Valid @RequestBody ShipmentRequest request) {
        return shipments.update(id, request);
    }

    /** Managers may move their own shipments forward (start, deliver, cancel). */
    @PutMapping("/{id}/status")
    public ShipmentResponse status(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return shipments.changeStatus(id, request.status());
    }

    @GetMapping("/{id}/temperature")
    public List<TemperaturePoint> temperature(@PathVariable Long id,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "500") int limit, @RequestParam(required = false) Integer points) {
        return readings.shipmentTemperatures(id, from, to, limit, points);
    }

    @GetMapping("/{id}/gps")
    public List<GpsPoint> gps(@PathVariable Long id, @RequestParam(defaultValue = "1000") int limit) {
        return readings.shipmentRoute(id, limit);
    }

    @GetMapping("/{id}/predictions")
    public List<PredictionResponse> predictions(@PathVariable Long id) {
        return shipments.predictions(id);
    }

    /** Asks the model now, instead of waiting for the next automatic check. */
    @PostMapping("/{id}/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    public PredictionResponse predictNow(@PathVariable Long id) {
        return spoilage.predictNow(id);
    }
}
