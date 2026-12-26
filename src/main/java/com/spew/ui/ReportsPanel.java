package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.CategoryDao;
import com.spew.dao.EntryDao;
import com.spew.dao.PartyDao;
import com.spew.model.Entry;
import com.spew.model.Workspace;
import com.spew.service.ExcelImportService;
import com.spew.service.ReportService;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

public class ReportsPanel extends JPanel {

    private final ReportService reportService;
    private final ExcelImportService importService = new ExcelImportService();
    private final AccountDao accountDao;
    private final PartyDao partyDao;
    private final CategoryDao categoryDao;
    private final EntryDao entryDao;
    private final Runnable onDataChanged;

    private Workspace currentWorkspace = Workspace.OFFICE;
    private ReportService.ReportData currentReport;

    private final JTextField fromField = new JTextField(Dates.toDisplay(LocalDate.now().withDayOfMonth(1)), 10);
    private final JTextField toField = new JTextField(Dates.todayDisplay(), 10);

    private final JLabel inLabel = new JLabel("₹0.00");
    private final JLabel outLabel = new JLabel("₹0.00");
    private final JLabel profitLabel = new JLabel("₹0.00");
    private final JLabel cashEndLabel = new JLabel("₹0.00");
    private final JLabel bankEndLabel = new JLabel("₹0.00");

    private final DefaultTableModel model;

    public ReportsPanel(ReportService reportService, AccountDao accountDao, PartyDao partyDao,
                         CategoryDao categoryDao, EntryDao entryDao, Runnable onDataChanged) {
        this.reportService = reportService;
        this.accountDao = accountDao;
        this.partyDao = partyDao;
        this.categoryDao = categoryDao;
        this.entryDao = entryDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel topControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        topControls.setBorder(BorderFactory.createTitledBorder("Date Range & Exports"));
        UiHelpers.setLargeFont(fromField, toField);
        JButton showBtn = new JButton("Show Report");
        JButton pdfBtn = new JButton("Save as PDF");
        JButton excelBtn = new JButton("Save as Excel");
        JButton importBtn = new JButton("Import Old Excel...");
        UiHelpers.setLargeFont(showBtn, pdfBtn, excelBtn, importBtn);

        topControls.add(new JLabel("From (DD/MM/YYYY):"));
        topControls.add(fromField);
        topControls.add(new JLabel("To:"));
        topControls.add(toField);
        topControls.add(showBtn);
        topControls.add(pdfBtn);
        topControls.add(excelBtn);
        topControls.add(importBtn);
        for (var c : topControls.getComponents()) c.setFont(UiHelpers.FONT_BASE);

        JPanel kpis = new JPanel(new GridLayout(1, 5, 10, 10));
        kpis.add(UiHelpers.createKpiCard("Money In", inLabel, UiHelpers.ACCENT_GREEN));
        kpis.add(UiHelpers.createKpiCard("Money Out", outLabel, UiHelpers.ACCENT_RED));
        kpis.add(UiHelpers.createKpiCard("Monthly Profit", profitLabel, UiHelpers.ACCENT_BLUE));
        kpis.add(UiHelpers.createKpiCard("Cash Balance", cashEndLabel, UiHelpers.ACCENT_BLUE));
        kpis.add(UiHelpers.createKpiCard("Bank Balance", bankEndLabel, UiHelpers.ACCENT_BLUE));

        JPanel north = new JPanel(new BorderLayout(10, 10));
        north.add(topControls, BorderLayout.NORTH);
        north.add(kpis, BorderLayout.CENTER);
        add(north, BorderLayout.NORTH);

        model = new DefaultTableModel(
                new String[]{"Date", "Party", "Category", "In/Out", "Paid From", "Amount", "Reason"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(model);
        UiHelpers.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        showBtn.addActionListener(e -> refresh(currentWorkspace));
        pdfBtn.addActionListener(e -> exportPdf());
        excelBtn.addActionListener(e -> exportExcel());
        importBtn.addActionListener(e -> importExcel());
    }

    public void refresh(Workspace ws) {
        this.currentWorkspace = ws;
        try {
            String startIso = Dates.toIso(fromField.getText());
            String endIso = Dates.toIso(toField.getText());
            currentReport = reportService.generate(ws, startIso, endIso);

            inLabel.setText(Money.format(currentReport.totalInPaise()));
            outLabel.setText(Money.format(currentReport.totalOutPaise()));
            profitLabel.setText(ws == Workspace.OFFICE ? Money.format(currentReport.monthlyProfitPaise()) : "N/A (Family)");
            cashEndLabel.setText(Money.format(currentReport.cashBalanceEndPaise()));
            bankEndLabel.setText(Money.format(currentReport.bankBalanceEndPaise()));

            model.setRowCount(0);
            for (Entry e : currentReport.entries()) {
                model.addRow(new Object[]{
                        Dates.toDisplay(e.getDate()),
                        e.getPartyName(),
                        e.getCategoryName(),
                        e.getDirection().getLabel(),
                        e.getPaidFrom().getLabel(),
                        Money.format(e.getAmountPaise()),
                        e.getReason()
                });
            }
        } catch (Exception ex) {
            UiHelpers.showError(this, "Report error: " + ex.getMessage());
        }
    }

    private void exportPdf() {
        if (currentReport == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("SPEW-" + currentWorkspace.name() + "-Report.pdf"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Path p = fc.getSelectedFile().toPath();
            if (!p.toString().toLowerCase().endsWith(".pdf")) {
                p = Path.of(p + ".pdf");
            }
            reportService.exportPdf(currentReport, p);
            UiHelpers.showInfo(this, "Saved PDF: " + p);
        } catch (Exception ex) {
            UiHelpers.showError(this, "PDF export failed: " + ex.getMessage());
        }
    }

    private void exportExcel() {
        if (currentReport == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("SPEW-" + currentWorkspace.name() + "-Report.xlsx"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Path p = fc.getSelectedFile().toPath();
            if (!p.toString().toLowerCase().endsWith(".xlsx")) {
                p = Path.of(p + ".xlsx");
            }
            reportService.exportExcel(currentReport, p);
            UiHelpers.showInfo(this, "Saved Excel: " + p);
        } catch (Exception ex) {
            UiHelpers.showError(this, "Excel export failed: " + ex.getMessage());
        }
    }

    private void importExcel() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Excel files (*.xlsx, *.xls)", "xlsx", "xls"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            List<ExcelImportService.ImportRow> rows = importService.parseExcel(fc.getSelectedFile().toPath());
            if (rows.isEmpty()) {
                UiHelpers.showInfo(this, "No data rows found in this Excel sheet.");
                return;
            }
            JFrame frame = (JFrame) SwingUtilities.getWindowAncestor(this);
            ExcelImportDialog dlg = new ExcelImportDialog(frame, rows, accountDao, partyDao, categoryDao, entryDao);
            dlg.setVisible(true);
            if (dlg.isImported()) {
                refresh(currentWorkspace);
                onDataChanged.run();
            }
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not read Excel file: " + ex.getMessage());
        }
    }
}
