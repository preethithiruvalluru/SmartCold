package com.smartcold.controller;

import com.smartcold.dto.DashboardDtos.Dashboard;
import com.smartcold.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboard;

    @GetMapping("/api/dashboard")
    public Dashboard dashboard() {
        return dashboard.load();
    }
}
