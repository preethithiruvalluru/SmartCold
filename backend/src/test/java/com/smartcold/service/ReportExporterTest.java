package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReportExporterTest {

    @Test
    void negativeNumbersStayNumbersButFormulasBecomeText() {
        assertThat(ReportExporter.cell(new BigDecimal("-22.5"))).isEqualTo("-22.5");
        assertThat(ReportExporter.cell("=1+1")).isEqualTo("\"'=1+1\"");
        assertThat(ReportExporter.cell("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
    }

    @Test
    void createsAPdfFile() {
        Report report = new Report("daily", "Test", "today", List.of("Unit", "Max C"),
                List.of(List.of("CR-1", new BigDecimal("7.5"))), List.of("note"));
        byte[] pdf = new ReportExporter().toPdf(report);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
