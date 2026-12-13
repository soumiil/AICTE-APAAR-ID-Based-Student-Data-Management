package com.aicte.apaar.validation.service;

import com.aicte.apaar.student.entity.UploadBatchError;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
public class BatchErrorReportService {

    private static final String[] TEMPLATE_HEADERS = {
            "programCode", "academicYear", "quotaType", "rollNumber",
            "apaarId", "fullName", "dateOfBirth", "gender",
            "email", "phone", "address", "domicileState", "nationality"
    };

    private static final String[] SAMPLE_ROW = {
            "BTECH-CSE", "2026-27", "GENERAL", "26CSE001",
            "100000000018", "Aarav Sharma", "2005-04-15", "MALE",
            "aarav.sharma@student.edu", "+919876500001", "Pune, Maharashtra", "Maharashtra", "INDIAN"
    };

    public byte[] generateErrorReportCsv(List<UploadBatchError> errors) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("Row Number", "APAAR ID (Masked)", "Student Name", "Rule Code",
                             "Severity", "Field Name", "Error Message", "Suggested Fix")
                     .build())) {
            for (UploadBatchError err : errors) {
                printer.printRecord(
                        err.getRowNumber(),
                        err.getApaarIdMasked(),
                        err.getStudentName(),
                        err.getRuleCode(),
                        err.getSeverity(),
                        err.getFieldName(),
                        err.getErrorMessage(),
                        err.getSuggestedFix()
                );
            }
            printer.flush();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate CSV error report", ex);
        }
    }

    public byte[] generateErrorReportXlsx(List<UploadBatchError> errors) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Validation Errors");
            String[] headers = {
                    "Row Number", "APAAR ID (Masked)", "Student Name", "Rule Code",
                    "Severity", "Field Name", "Error Message", "Suggested Fix"
            };

            CellStyle headerStyle = createHeaderStyle(workbook);
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (UploadBatchError err : errors) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(err.getRowNumber());
                row.createCell(1).setCellValue(nullSafe(err.getApaarIdMasked()));
                row.createCell(2).setCellValue(nullSafe(err.getStudentName()));
                row.createCell(3).setCellValue(nullSafe(err.getRuleCode()));
                row.createCell(4).setCellValue(nullSafe(err.getSeverity()));
                row.createCell(5).setCellValue(nullSafe(err.getFieldName()));
                row.createCell(6).setCellValue(nullSafe(err.getErrorMessage()));
                row.createCell(7).setCellValue(nullSafe(err.getSuggestedFix()));
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate XLSX error report", ex);
        }
    }

    public byte[] generateTemplateCsv() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader(TEMPLATE_HEADERS)
                     .build())) {
            printer.printRecord((Object[]) SAMPLE_ROW);
            printer.flush();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate CSV template", ex);
        }
    }

    public byte[] generateTemplateXlsx() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Student Upload Template");
            CellStyle headerStyle = createHeaderStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(TEMPLATE_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            Row sampleRow = sheet.createRow(1);
            for (int i = 0; i < SAMPLE_ROW.length; i++) {
                sampleRow.createCell(i).setCellValue(SAMPLE_ROW[i]);
            }

            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate XLSX template", ex);
        }
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private String nullSafe(String val) {
        return val == null ? "" : val;
    }
}
