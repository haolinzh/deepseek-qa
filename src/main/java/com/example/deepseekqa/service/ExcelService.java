package com.example.deepseekqa.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service
public class ExcelService {

    public ExcelData read(Path file, String sheetName) throws IOException {
        try (InputStream in = Files.newInputStream(file);
             Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = resolveSheet(wb, sheetName);
            DataFormatter formatter = new DataFormatter();
            List<String> header = new ArrayList<>();
            List<List<String>> rows = new ArrayList<>();
            int colCount = 0;
            boolean first = true;
            for (Row row : sheet) {
                List<String> cells = readRow(row, formatter);
                colCount = Math.max(colCount, cells.size());
                if (first) {
                    header = cells;
                    first = false;
                } else {
                    rows.add(cells);
                }
            }
            header = pad(header, colCount);
            for (int i = 0; i < rows.size(); i++) {
                rows.set(i, pad(rows.get(i), colCount));
            }
            return new ExcelData(header, rows);
        }
    }

    private Sheet resolveSheet(Workbook wb, String sheetName) {
        if (sheetName == null || sheetName.isBlank()) {
            return wb.getSheetAt(0);
        }
        Sheet sheet = wb.getSheet(sheetName.trim());
        if (sheet == null) {
            throw new IllegalArgumentException("找不到 sheet「" + sheetName.trim() + "」，可用 sheet: " + sheetNames(wb));
        }
        return sheet;
    }

    private List<String> sheetNames(Workbook wb) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            names.add(wb.getSheetName(i));
        }
        return names;
    }

    public void write(Path file, List<String> header, List<List<String>> rows) throws IOException {
        writeSheets(file, List.of(new SheetData("result", header, rows)));
    }

    public void writeSheets(Path file, List<SheetData> sheets) throws IOException {
        Files.createDirectories(file.getParent());
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            for (SheetData sd : sheets) {
                writeSheet(wb.createSheet(sd.sheetName()), sd.header(), sd.rows());
            }
            try (OutputStream os = Files.newOutputStream(file)) {
                wb.write(os);
            }
        }
    }

    private void writeSheet(Sheet sheet, List<String> header, List<List<String>> rows) {
        Row headerRow = sheet.createRow(0);
        for (int c = 0; c < header.size(); c++) {
            headerRow.createCell(c).setCellValue(header.get(c));
        }
        for (int r = 0; r < rows.size(); r++) {
            Row row = sheet.createRow(r + 1);
            List<String> vals = rows.get(r);
            for (int c = 0; c < vals.size(); c++) {
                String v = vals.get(c);
                row.createCell(c).setCellValue(v == null ? "" : v);
            }
        }
        autoSize(sheet, header.size());
    }

    private List<String> readRow(Row row, DataFormatter formatter) {
        List<String> cells = new ArrayList<>();
        if (row == null) {
            return cells;
        }
        for (int c = 0; c < row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            cells.add(cell == null ? "" : formatter.formatCellValue(cell).trim());
        }
        while (!cells.isEmpty() && cells.get(cells.size() - 1).isEmpty()) {
            cells.remove(cells.size() - 1);
        }
        return cells;
    }

    private List<String> pad(List<String> list, int size) {
        List<String> out = new ArrayList<>(list);
        while (out.size() < size) {
            out.add("");
        }
        return out;
    }

    private void autoSize(Sheet sheet, int colCount) {
        for (int c = 0; c < colCount; c++) {
            sheet.autoSizeColumn(c);
            sheet.setColumnWidth(c, Math.min(sheet.getColumnWidth(c), 40 * 256));
        }
    }
}
