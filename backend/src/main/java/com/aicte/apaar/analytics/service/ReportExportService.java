package com.aicte.apaar.analytics.service;

import com.aicte.apaar.analytics.dto.BureauDashboardResponse;
import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.exception.BadRequestException;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ReportExportService {

    public enum ReportType {
        INTAKE_COMPLIANCE,
        QUOTA_UTILIZATION,
        ANOMALY_AUDIT
    }

    private final AnalyticsService analyticsService;
    private final AuditLogService auditLogService;

    public byte[] exportReport(ReportType reportType, String format, String academicYear, UserPrincipal actor) {
        String normalizedFormat = (format == null || format.isBlank())
                ? "PDF"
                : format.trim().toUpperCase(Locale.ROOT);

        BureauDashboardResponse bureau = analyticsService.getBureauDashboard(academicYear);
        ReportDataset dataset = buildDataset(reportType, bureau);

        byte[] bytes = switch (normalizedFormat) {
            case "PDF" -> toPdf(dataset);
            case "XLSX" -> toXlsx(dataset);
            case "CSV" -> toCsv(dataset);
            default -> throw new BadRequestException(
                    "Unsupported report format: " + format + ". Supported formats: PDF, XLSX, CSV");
        };

        if (actor != null) {
            auditLogService.record(
                    actor.getId(),
                    actor.getEmail(),
                    actor.getRole().name(),
                    actor.getInstitutionId(),
                    "REGULATORY_REPORT_EXPORTED",
                    "REGULATORY_REPORT",
                    reportType.name(),
                    "Exported " + reportType + " as " + normalizedFormat + " for " + bureau.getAcademicYear()
            );
        }

        return bytes;
    }

    private ReportDataset buildDataset(ReportType type, BureauDashboardResponse bureau) {
        return switch (type) {
            case INTAKE_COMPLIANCE -> {
                String title = "AICTE Intake vs. Actual Admission Compliance Report (" + bureau.getAcademicYear() + ")";
                String[] headers = {"AICTE ID", "Institution", "State", "Approved Intake", "Verified Admissions", "Fill Rate (%)", "Risk Band"};
                List<String[]> rows = bureau.getInstitutionRiskLeaderboard().stream()
                        .map(i -> {
                            double fill = i.getApprovedIntake() > 0
                                    ? Math.round((i.getVerifiedAdmissions() * 1000.0) / i.getApprovedIntake()) / 10.0
                                    : 0.0;
                            return new String[]{
                                    i.getAictePermanentId(),
                                    i.getInstitutionName(),
                                    i.getState(),
                                    String.valueOf(i.getApprovedIntake()),
                                    String.valueOf(i.getVerifiedAdmissions()),
                                    String.valueOf(fill),
                                    i.getRiskBand()
                            };
                        })
                        .toList();
                yield new ReportDataset(title, headers, rows);
            }
            case QUOTA_UTILIZATION -> {
                String title = "Supernumerary & Foreign Quota Utilization Report (" + bureau.getAcademicYear() + ")";
                String[] headers = {"Quota Category", "Sanctioned Seats", "Filled Seats", "Remaining Seats", "Utilization (%)"};
                List<String[]> rows = bureau.getQuotaUtilization().stream()
                        .map(q -> new String[]{
                                q.getQuotaType().name(),
                                String.valueOf(q.getSanctionedSeats()),
                                String.valueOf(q.getFilledSeats()),
                                String.valueOf(Math.max(0, q.getSanctionedSeats() - q.getFilledSeats())),
                                String.valueOf(q.getUtilizationPercent())
                        })
                        .toList();
                yield new ReportDataset(title, headers, rows);
            }
            case ANOMALY_AUDIT -> {
                String title = "Validation Anomaly & Duplicate Audit Summary (" + bureau.getAcademicYear() + ")";
                String[] headers = {"Institution", "Alert Type", "Severity", "Z-Score", "Status", "Description"};
                List<String[]> rows = new ArrayList<>();
                for (AnomalyAlert alert : bureau.getAnomalyAlerts()) {
                    rows.add(new String[]{
                            alert.getInstitutionName(),
                            alert.getAlertType(),
                            alert.getSeverity(),
                            alert.getZScore() != null ? String.valueOf(alert.getZScore()) : "N/A",
                            alert.isResolved() ? "RESOLVED" : "OPEN",
                            alert.getDescription()
                    });
                }
                if (rows.isEmpty()) {
                    rows.add(new String[]{"ALL", "NONE", "LOW", "0.0", "CLEAN", "No active anomaly alerts detected."});
                }
                yield new ReportDataset(title, headers, rows);
            }
        };
    }

    private byte[] toCsv(ReportDataset ds) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(ds.headers()).build())) {
            for (String[] row : ds.rows()) {
                printer.printRecord((Object[]) row);
            }
            printer.flush();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate CSV report", ex);
        }
    }

    private byte[] toXlsx(ReportDataset ds) {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("AICTE Report");
            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font font = wb.createFont();
            font.setBold(true);
            headerStyle.setFont(font);

            Row titleRow = sheet.createRow(0);
            titleRow.createCell(0).setCellValue(ds.title());

            Row headerRow = sheet.createRow(2);
            for (int i = 0; i < ds.headers().length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(ds.headers()[i]);
                cell.setCellStyle(headerStyle);
            }

            int r = 3;
            for (String[] dataRow : ds.rows()) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < dataRow.length; c++) {
                    row.createCell(c).setCellValue(dataRow[c]);
                }
            }

            for (int i = 0; i < ds.headers().length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate XLSX report", ex);
        }
    }

    private byte[] toPdf(ReportDataset ds) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 30, 30, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(15, 41, 74));
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);

            Paragraph p = new Paragraph(ds.title(), titleFont);
            p.setAlignment(Element.ALIGN_CENTER);
            doc.add(p);

            Paragraph meta = new Paragraph("Generated by AICTE Regulation Bureau Platform • " + Instant.now(), metaFont);
            meta.setAlignment(Element.ALIGN_CENTER);
            meta.setSpacingAfter(14);
            doc.add(meta);

            PdfPTable table = new PdfPTable(ds.headers().length);
            table.setWidthPercentage(100);
            for (String h : ds.headers()) {
                PdfPCell hc = new PdfPCell(new Phrase(h, headerFont));
                hc.setBackgroundColor(new Color(15, 41, 74));
                hc.setPadding(6);
                table.addCell(hc);
            }
            for (String[] row : ds.rows()) {
                for (String val : row) {
                    PdfPCell cell = new PdfPCell(new Phrase(val != null ? val : "", cellFont));
                    cell.setPadding(5);
                    table.addCell(cell);
                }
            }

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate PDF report", ex);
        }
    }

    private record ReportDataset(String title, String[] headers, List<String[]> rows) {}
}
