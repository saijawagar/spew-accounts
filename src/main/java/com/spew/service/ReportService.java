package com.spew.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.spew.dao.AccountDao;
import com.spew.dao.EntryDao;
import com.spew.dao.JobDao;
import com.spew.dao.SmallWorkDao;
import com.spew.db.Database;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.SmallWork;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

public class ReportService {

    public record ReportData(
            Workspace workspace,
            String startIso,
            String endIso,
            List<Entry> entries,
            List<SmallWork> smallWorks,
            long totalInPaise,
            long totalOutPaise,
            long completedJobProfitPaise,
            long smallWorksProfitPaise,
            long generalExpensesPaise,
            long monthlyProfitPaise,
            long cashBalanceEndPaise,
            long bankBalanceEndPaise
    ) {}

    private final AccountDao accountDao;
    private final EntryDao entryDao;
    private final JobDao jobDao;
    private final SmallWorkDao smallWorkDao;

    public ReportService(Database db) {
        this.accountDao = new AccountDao(db);
        this.entryDao = new EntryDao(db);
        this.jobDao = new JobDao(db);
        this.smallWorkDao = new SmallWorkDao(db);
    }

    public ReportData generate(Workspace ws, String startIso, String endIso) throws SQLException {
        List<Entry> entries = entryDao.findByWorkspaceAndRange(ws, startIso, endIso);
        List<SmallWork> smallWorks = ws == Workspace.OFFICE
                ? smallWorkDao.findByDateRange(startIso, endIso)
                : List.of();

        long totalIn = 0;
        long totalOut = 0;
        for (Entry e : entries) {
            if (e.getDirection() == Direction.IN) totalIn += e.getAmountPaise();
            else totalOut += e.getAmountPaise();
        }
        for (SmallWork sw : smallWorks) {
            totalIn += sw.getAmountReceivedPaise();
            totalOut += sw.getProductCostPaise();
        }

        long jobProfit = ws == Workspace.OFFICE ? jobDao.getCompletedJobProfitTotal(startIso, endIso) : 0L;
        long swProfit = ws == Workspace.OFFICE ? smallWorkDao.getSmallWorksProfitTotal(startIso, endIso) : 0L;
        long genExp = ws == Workspace.OFFICE ? entryDao.getGeneralExpensesTotal(startIso, endIso) : 0L;
        long monthlyProfit = jobProfit + swProfit - genExp;

        Account cashAcc = accountDao.findByWorkspaceAndType(ws, AccountType.CASH);
        Account bankAcc = accountDao.findByWorkspaceAndType(ws, AccountType.BANK);
        long cashEnd = accountDao.getCalculatedBalanceUpTo(cashAcc.getId(), endIso);
        long bankEnd = accountDao.getCalculatedBalanceUpTo(bankAcc.getId(), endIso);

        return new ReportData(
                ws, startIso, endIso, entries, smallWorks,
                totalIn, totalOut, jobProfit, swProfit, genExp, monthlyProfit,
                cashEnd, bankEnd
        );
    }

    public void exportPdf(ReportData data, Path outputPath) throws IOException {
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        try (FileOutputStream fos = new FileOutputStream(outputPath.toFile())) {
            PdfWriter.getInstance(doc, fos);
            doc.open();

            Font titleFont = new Font(Font.HELVETICA, 16, Font.BOLD, new Color(20, 45, 90));
            Font subFont = new Font(Font.HELVETICA, 11, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 9, Font.NORMAL);
            Font headerFont = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);

            Paragraph title = new Paragraph("Sri Periyandavar Engineering Works — " + data.workspace().getLabel() + " Report", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph range = new Paragraph(
                    "Period: " + Dates.toDisplay(data.startIso()) + " to " + Dates.toDisplay(data.endIso()),
                    subFont);
            range.setAlignment(Element.ALIGN_CENTER);
            range.setSpacingAfter(12);
            doc.add(range);

            PdfPTable summaryTable = new PdfPTable(2);
            summaryTable.setWidthPercentage(100);
            summaryTable.setSpacingAfter(12);
            addSummaryRow(summaryTable, "Total Money In", Money.format(data.totalInPaise()), bodyFont);
            addSummaryRow(summaryTable, "Total Money Out", Money.format(data.totalOutPaise()), bodyFont);
            if (data.workspace() == Workspace.OFFICE) {
                addSummaryRow(summaryTable, "Completed Job Profits", Money.format(data.completedJobProfitPaise()), bodyFont);
                addSummaryRow(summaryTable, "Small Works Profit", Money.format(data.smallWorksProfitPaise()), bodyFont);
                addSummaryRow(summaryTable, "General Expenses", Money.format(data.generalExpensesPaise()), bodyFont);
                addSummaryRow(summaryTable, "Monthly Profit (Jobs + Small Works - General)", Money.format(data.monthlyProfitPaise()), subFont);
            }
            addSummaryRow(summaryTable, "Cash Balance (End of Period)", Money.format(data.cashBalanceEndPaise()), subFont);
            addSummaryRow(summaryTable, "Bank Balance (End of Period)", Money.format(data.bankBalanceEndPaise()), subFont);
            doc.add(summaryTable);

            PdfPTable table = new PdfPTable(new float[]{1.4f, 1.8f, 1.8f, 1.2f, 1.5f, 1.3f, 2.2f});
            table.setWidthPercentage(100);
            String[] cols = {"Date", "Party", "Category", "In/Out", "Paid From", "Amount", "Reason"};
            for (String c : cols) {
                PdfPCell cell = new PdfPCell(new Phrase(c, headerFont));
                cell.setBackgroundColor(new Color(30, 58, 108));
                cell.setPadding(5);
                table.addCell(cell);
            }

            for (Entry e : data.entries()) {
                table.addCell(new Phrase(Dates.toDisplay(e.getDate()), bodyFont));
                table.addCell(new Phrase(e.getPartyName() == null ? "" : e.getPartyName(), bodyFont));
                table.addCell(new Phrase(e.getCategoryName(), bodyFont));
                table.addCell(new Phrase(e.getDirection().name(), bodyFont));
                table.addCell(new Phrase(e.getPaidFrom().getLabel(), bodyFont));
                table.addCell(new Phrase(Money.format(e.getAmountPaise()), bodyFont));
                String reason = e.getReason() == null ? "" : e.getReason();
                if (e.isFaultyOrReplaced()) reason = "[FAULTY/REPLACED] " + reason;
                if (e.isTakenForHome()) reason = "[TAKEN FOR HOME] " + reason;
                table.addCell(new Phrase(reason, bodyFont));
            }

            for (SmallWork sw : data.smallWorks()) {
                table.addCell(new Phrase(Dates.toDisplay(sw.getDate()), bodyFont));
                table.addCell(new Phrase(sw.getCustomerName() == null ? "" : sw.getCustomerName(), bodyFont));
                table.addCell(new Phrase("Small Work", bodyFont));
                table.addCell(new Phrase("IN", bodyFont));
                table.addCell(new Phrase(sw.getAccountName(), bodyFont));
                table.addCell(new Phrase(Money.format(sw.getProfitPaise()), bodyFont));
                table.addCell(new Phrase(sw.getDescription() + " (Rec: " + Money.format(sw.getAmountReceivedPaise())
                        + ", Cost: " + Money.format(sw.getProductCostPaise()) + ")", bodyFont));
            }

            doc.add(table);
            doc.close();
        }
    }

    public void exportExcel(ReportData data, Path outputPath) throws IOException {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet(data.workspace().getLabel() + " Day Book");
            org.apache.poi.ss.usermodel.Font boldFont = wb.createFont();
            boldFont.setBold(true);
            CellStyle boldStyle = wb.createCellStyle();
            boldStyle.setFont(boldFont);

            int r = 0;
            Row titleRow = sheet.createRow(r++);
            Cell tc = titleRow.createCell(0);
            tc.setCellValue("Sri Periyandavar Engineering Works - " + data.workspace().getLabel()
                    + " (" + Dates.toDisplay(data.startIso()) + " to " + Dates.toDisplay(data.endIso()) + ")");
            tc.setCellStyle(boldStyle);

            r++;
            Row header = sheet.createRow(r++);
            String[] cols = {"Date", "Party", "Category", "Job", "In/Out", "Account", "Paid From", "Amount (Rs)", "Workers", "Faulty/Replaced", "Reason"};
            for (int i = 0; i < cols.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(cols[i]);
                cell.setCellStyle(boldStyle);
            }

            for (Entry e : data.entries()) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(Dates.toDisplay(e.getDate()));
                row.createCell(1).setCellValue(e.getPartyName() == null ? "" : e.getPartyName());
                row.createCell(2).setCellValue(e.getCategoryName());
                row.createCell(3).setCellValue(e.getJobTitle() == null ? "" : e.getJobTitle());
                row.createCell(4).setCellValue(e.getDirection().name());
                row.createCell(5).setCellValue(e.getAccountName());
                row.createCell(6).setCellValue(e.getPaidFrom().getLabel());
                row.createCell(7).setCellValue(e.getAmountPaise() / 100.0);
                row.createCell(8).setCellValue(e.getWorkersCount() == null ? "" : String.valueOf(e.getWorkersCount()));
                row.createCell(9).setCellValue(e.isFaultyOrReplaced() ? "Yes" : "");
                row.createCell(10).setCellValue(e.getReason() == null ? "" : e.getReason());
            }

            if (!data.smallWorks().isEmpty()) {
                Sheet swSheet = wb.createSheet("Small Works");
                Row swHeader = swSheet.createRow(0);
                String[] swCols = {"Date", "Work Description", "Customer", "Account", "Received (Rs)", "Product Cost (Rs)", "Profit (Rs)"};
                for (int i = 0; i < swCols.length; i++) {
                    Cell cell = swHeader.createCell(i);
                    cell.setCellValue(swCols[i]);
                    cell.setCellStyle(boldStyle);
                }
                int sr = 1;
                for (SmallWork sw : data.smallWorks()) {
                    Row row = swSheet.createRow(sr++);
                    row.createCell(0).setCellValue(Dates.toDisplay(sw.getDate()));
                    row.createCell(1).setCellValue(sw.getDescription());
                    row.createCell(2).setCellValue(sw.getCustomerName() == null ? "" : sw.getCustomerName());
                    row.createCell(3).setCellValue(sw.getAccountName());
                    row.createCell(4).setCellValue(sw.getAmountReceivedPaise() / 100.0);
                    row.createCell(5).setCellValue(sw.getProductCostPaise() / 100.0);
                    row.createCell(6).setCellValue(sw.getProfitPaise() / 100.0);
                }
                for (int i = 0; i < swCols.length; i++) swSheet.autoSizeColumn(i);
            }

            r++;
            Row sumRow1 = sheet.createRow(r++);
            sumRow1.createCell(0).setCellValue("Cash Balance (End):");
            sumRow1.createCell(1).setCellValue(data.cashBalanceEndPaise() / 100.0);
            Row sumRow2 = sheet.createRow(r++);
            sumRow2.createCell(0).setCellValue("Bank Balance (End):");
            sumRow2.createCell(1).setCellValue(data.bankBalanceEndPaise() / 100.0);
            if (data.workspace() == Workspace.OFFICE) {
                Row sumRow3 = sheet.createRow(r++);
                sumRow3.createCell(0).setCellValue("Monthly Profit:");
                sumRow3.createCell(1).setCellValue(data.monthlyProfitPaise() / 100.0);
            }

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            try (FileOutputStream fos = new FileOutputStream(outputPath.toFile())) {
                wb.write(fos);
            }
        }
    }

    private void addSummaryRow(PdfPTable table, String label, String value, Font font) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, font));
        c1.setPadding(5);
        PdfPCell c2 = new PdfPCell(new Phrase(value, font));
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(5);
        table.addCell(c1);
        table.addCell(c2);
    }
}
