package com.smartcold.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/** Turns a report into a CSV file (opens in Excel) or a PDF file. */
@Component
public class ReportExporter {

    public byte[] toCsv(Report report) {
        StringBuilder csv = new StringBuilder("\uFEFF");   // tells Excel the file is UTF-8
        csv.append(line(List.of(report.title()))).append(line(List.of(report.period()))).append("\r\n");
        csv.append(line(report.columns().stream().map(c -> (Object) c).toList()));
        report.rows().forEach(row -> csv.append(line(row)));
        if (!report.notes().isEmpty()) {
            csv.append("\r\n");
            report.notes().forEach(note -> csv.append(line(List.of(note))));
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] toPdf(Report report) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 30, 30, 30, 30);
        PdfWriter.getInstance(document, out);
        document.open();
        document.add(new Paragraph("SmartCold - " + report.title(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
        Paragraph period = new Paragraph(report.period(), FontFactory.getFont(FontFactory.HELVETICA, 10));
        period.setSpacingAfter(10);
        document.add(period);

        PdfPTable table = new PdfPTable(report.columns().size());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        Font header = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
        Font body = FontFactory.getFont(FontFactory.HELVETICA, 9);
        report.columns().forEach(column -> {
            PdfPCell cell = new PdfPCell(new Phrase(column, header));
            cell.setGrayFill(0.85f);
            table.addCell(cell);
        });
        report.rows().forEach(row -> row.forEach(value -> {
            PdfPCell cell = new PdfPCell(new Phrase(value == null ? "-" : value.toString(), body));
            cell.setHorizontalAlignment(value instanceof Number ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(cell);
        }));
        document.add(table);

        if (report.rows().isEmpty()) {
            document.add(new Paragraph("No data for this period.", body));
        }
        report.notes().forEach(note -> document.add(new Paragraph(note, body)));
        document.close();
        return out.toByteArray();
    }

    static String line(List<?> cells) {
        return cells.stream().map(ReportExporter::cell).collect(Collectors.joining(",")) + "\r\n";
    }

    /** Quotes text, and stops spreadsheet programs from running a text cell as a formula. */
    static String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number) {
            return value.toString();
        }
        String text = value.toString();
        if (text.length() > 1 && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
