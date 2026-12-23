package com.smartcold.controller;

import java.util.List;

import com.smartcold.dto.DeviceDtos.*;
import com.smartcold.service.DeviceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService devices;

    @GetMapping("/devices")
    public List<DeviceResponse> list() {
        return devices.list();
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public DeviceResponse create(@Valid @RequestBody DeviceRequest request) {
        return devices.create(request);
    }

    @PutMapping("/devices/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public DeviceResponse update(@PathVariable Long id, @Valid @RequestBody DeviceUpdateRequest request) {
        return devices.update(id, request);
    }

    @PutMapping("/sensors/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public SensorResponse sensorStatus(@PathVariable Long id, @Valid @RequestBody SensorStatusRequest request) {
        return devices.setSensorStatus(id, request);
    }
}
