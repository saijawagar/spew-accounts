package com.spew.service;

import com.spew.dao.CategoryDao;
import com.spew.model.Direction;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads existing Excel files (.xlsx / .xls) read-only without touching the originals.
 * Flags mixed/ambiguous dates (e.g. day/month vs month/day) and normalizes category spellings
 * so the user can review every row before saving.
 */
public class ExcelImportService {

    public static class ImportRow {
        public boolean include = true;
        public String dateDisplay;
        public boolean dateUncertain;
        public Workspace workspace = Workspace.OFFICE;
        public String partyName = "";
        public String categoryName = "";
        public Direction direction = Direction.OUT;
        public long amountPaise;
        public String accountType = "CASH"; // CASH or BANK
        public String reason = "";
        public String note = "";
    }

    public List<ImportRow> parseExcel(Path filePath) throws IOException {
        List<ImportRow> rows = new ArrayList<>();
        try (InputStream is = Files.newInputStream(filePath);
             Workbook wb = WorkbookFactory.create(is)) {
            Sheet sheet = wb.getSheetAt(0);
            boolean firstRow = true;
            for (Row row : sheet) {
                if (row == null) continue;
                String c0 = cellAsString(row.getCell(0));
                String c1 = cellAsString(row.getCell(1));
                String c2 = cellAsString(row.getCell(2));
                String c3 = cellAsString(row.getCell(3));
                String c4 = cellAsString(row.getCell(4));
                String c5 = cellAsString(row.getCell(5));

                if (firstRow && (c0.toLowerCase().contains("date") || c1.toLowerCase().contains("name") || c2.toLowerCase().contains("detail"))) {
                    firstRow = false;
                    continue;
                }
                firstRow = false;

                if (c0.isBlank() && c1.isBlank() && c2.isBlank() && c3.isBlank() && c4.isBlank()) {
                    continue;
                }

                ImportRow ir = new ImportRow();
                parseDateCell(row.getCell(0), c0, ir);
                ir.partyName = c1.trim();
                ir.categoryName = CategoryDao.normalizeSpelling(c2.isBlank() ? "Miscellaneous" : c2);

                // Try columns 3 & 4 as In / Out or Amount
                long inAmt = tryParsePaise(c3);
                long outAmt = tryParsePaise(c4);
                if (inAmt > 0 && outAmt == 0) {
                    ir.direction = Direction.IN;
                    ir.amountPaise = inAmt;
                } else if (outAmt > 0) {
                    ir.direction = Direction.OUT;
                    ir.amountPaise = outAmt;
                } else if (inAmt > 0) {
                    ir.direction = Direction.OUT;
                    ir.amountPaise = inAmt;
                } else {
                    ir.include = false;
                    ir.note = "No amount found";
                }

                if (c5.toLowerCase().contains("bank")) {
                    ir.accountType = "BANK";
                }
                ir.reason = c5.trim();
                rows.add(ir);
            }
        }
        return rows;
    }

    private void parseDateCell(Cell cell, String raw, ImportRow ir) {
        if (cell != null && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            LocalDate d = cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            ir.dateDisplay = Dates.toDisplay(d);
            // Flag if day <= 12 and month <= 12 and day != month, because Excel may have swapped DD/MM and MM/DD
            if (d.getDayOfMonth() <= 12 && d.getMonthValue() <= 12 && d.getDayOfMonth() != d.getMonthValue()) {
                ir.dateUncertain = true;
                ir.note = "Check day/month";
            }
            return;
        }
        try {
            LocalDate d = Dates.parseDisplay(raw);
            ir.dateDisplay = Dates.toDisplay(d);
            if (d.getDayOfMonth() <= 12 && d.getMonthValue() <= 12 && d.getDayOfMonth() != d.getMonthValue()) {
                ir.dateUncertain = true;
                ir.note = "Check day/month";
            }
        } catch (Exception ex) {
            ir.dateDisplay = Dates.todayDisplay();
            ir.dateUncertain = true;
            ir.note = "Unparsed date: " + raw;
        }
    }

    private long tryParsePaise(String text) {
        if (text == null || text.isBlank()) return 0L;
        try {
            return Math.abs(Money.parsePaise(text));
        } catch (Exception e) {
            return 0L;
        }
    }

    private String cellAsString(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                double v = cell.getNumericCellValue();
                if (v == Math.floor(v)) yield String.valueOf((long) v);
                yield String.valueOf(v);
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield String.valueOf(cell.getNumericCellValue());
                } catch (Exception e) {
                    yield cell.getStringCellValue();
                }
            }
            default -> "";
        };
    }
}
