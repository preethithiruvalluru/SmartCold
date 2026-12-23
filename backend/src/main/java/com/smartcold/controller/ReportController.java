package com.smartcold.controller;

import java.time.LocalDate;

import com.smartcold.exception.ApiException;
import com.smartcold.service.Report;
import com.smartcold.service.ReportExporter;
import com.smartcold.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Reports on screen (json) or as a download (csv, pdf). */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reports;
    private final ReportExporter exporter;

    @GetMapping("/{type}")
    public ResponseEntity<?> report(@PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long shipmentId,
            @RequestParam(defaultValue = "json") String format) {
        Report report = reports.build(type, from, to, shipmentId);
        return switch (format) {
            case "json" -> ResponseEntity.ok(report);
            case "csv" -> download(exporter.toCsv(report), MediaType.parseMediaType("text/csv;charset=UTF-8"),
                    report.type() + "-report.csv");
            case "pdf" -> download(exporter.toPdf(report), MediaType.APPLICATION_PDF, report.type() + "-report.pdf");
            default -> throw ApiException.badRequest("format must be json, csv or pdf");
        };
    }

    private static ResponseEntity<byte[]> download(byte[] file, MediaType type, String name) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .body(file);
    }
}
