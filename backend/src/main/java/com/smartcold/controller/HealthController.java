package com.smartcold.controller;

import java.time.Instant;
import java.util.Map;

import com.smartcold.mqtt.MqttConnection;
import com.smartcold.service.MlClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Quick check that the server, the database, MQTT and the prediction service are working. No login needed. */
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final JdbcTemplate jdbc;
    private final MqttConnection mqtt;
    private final MlClient ml;

    /** For the hosting platform. A restart does not repair the database, so this one does not look at it. */
    @GetMapping("/api/live")
    public Map<String, String> live() {
        return Map.of("status", "UP");
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        String database;
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            database = "UP";
        } catch (Exception e) {
            database = "DOWN";
        }
        HttpStatus status = database.equals("UP") ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status)
                .body(Map.of("status", "UP", "database", database, "mqtt", mqtt.state(),
                        "predictions", ml.state(), "time", Instant.now()));
    }
}
