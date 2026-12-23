package com.smartcold.controller;

import java.util.List;

import com.smartcold.dto.AlertDtos.AlertResponse;
import com.smartcold.entity.Alert;
import com.smartcold.service.AlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alerts;

    @GetMapping
    public List<AlertResponse> list(@RequestParam(required = false) Alert.Status status,
            @RequestParam(required = false) Alert.Severity severity,
            @RequestParam(defaultValue = "100") int limit) {
        return alerts.list(status, severity, limit);
    }

    @PutMapping("/{id}/resolve")
    public AlertResponse resolve(@PathVariable Long id) {
        return alerts.resolve(id);
    }
}
