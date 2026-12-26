package com.spew.ui;

import com.spew.dao.JobDao;
import com.spew.dao.PartyDao;
import com.spew.db.Database;
import com.spew.model.Job;
import com.spew.model.Party;
import com.spew.service.BillPdfService;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Quotation and Bill generator using the sample designs on pages 5-6 of the spec.
 */
public class BillsPanel extends JPanel {

    private final Database db;
    private final PartyDao partyDao;
    private final JobDao jobDao;
    private final BillPdfService pdfService;
    private final DefaultTableModel historyModel;

    public BillsPanel(Database db, PartyDao partyDao, JobDao jobDao) {
        this.db = db;
        this.partyDao = partyDao;
        this.jobDao = jobDao;
        this.pdfService = new BillPdfService(db);

        setLayout(new BorderLayout(16, 16));
        setBorder(new EmptyBorder(20, 24, 20, 24));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 28, 16));
        JButton quotationBtn = new JButton("Quotation");
        JButton billBtn = new JButton("Bill");
        quotationBtn.setFont(UiHelpers.FONT_KPI);
        billBtn.setFont(UiHelpers.FONT_KPI);
        quotationBtn.setPreferredSize(new Dimension(240, 80));
        billBtn.setPreferredSize(new Dimension(240, 80));

        quotationBtn.addActionListener(e -> openEditor("QUOTATION"));
        billBtn.addActionListener(e -> openEditor("BILL"));

        btnPanel.add(quotationBtn);
        btnPanel.add(billBtn);
        add(btnPanel, BorderLayout.NORTH);

        historyModel = new DefaultTableModel(
                new String[]{"Type", "No.", "Date", "Customer", "Total (₹)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(historyModel);
        UiHelpers.styleTable(table);
        JPanel histPanel = new JPanel(new BorderLayout());
        histPanel.setBorder(BorderFactory.createTitledBorder("Saved Quotations & Bills"));
        histPanel.add(new JScrollPane(table), BorderLayout.CENTER);
        add(histPanel, BorderLayout.CENTER);

        refresh();
    }

    public void refresh() {
        historyModel.setRowCount(0);
        String sql = """
            SELECT b.kind, b.number, b.date, COALESCE(p.name, ''), COALESCE(SUM(bi.rate_paise * bi.quantity), 0)
            FROM bill b
            LEFT JOIN party p ON p.id = b.party_id
            LEFT JOIN bill_item bi ON bi.bill_id = b.id
            GROUP BY b.id
            ORDER BY b.date DESC, b.id DESC
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                historyModel.addRow(new Object[]{
                        rs.getString(1),
                        rs.getString(2),
                        Dates.toDisplay(rs.getString(3)),
                        rs.getString(4),
                        Money.format(rs.getLong(5))
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading bills: " + ex.getMessage());
        }
    }

    private void openEditor(String kind) {
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, "QUOTATION".equals(kind) ? "Create Quotation PDF" : "Create Bill PDF", true);
        dlg.setSize(760, 560);
        dlg.setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        List<String> partyNames = List.of();
        List<Job> jobs = List.of();
        try {
            partyNames = partyDao.findAll().stream().map(Party::getName).toList();
            jobs = jobDao.findAll();
        } catch (SQLException ignored) {}

        JComboBox<String> nameCombo = UiHelpers.createAutocompleteCombo(partyNames);
        JTextField phoneField = new JTextField(14);
        JTextField noField = new JTextField(10);
        JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
        JComboBox<Job> jobCombo = new JComboBox<>();
        jobCombo.addItem(null);
        for (Job j : jobs) jobCombo.addItem(j);

        UiHelpers.setLargeFont(phoneField, noField, dateField, jobCombo);

        g.gridx = 0; g.gridy = 0; form.add(new JLabel("Customer Name *:"), g);
        g.gridx = 1; g.weightx = 1; form.add(nameCombo, g);
        g.gridx = 2; g.weightx = 0; form.add(new JLabel("No.:"), g);
        g.gridx = 3; form.add(noField, g);

        g.gridy = 1;
        g.gridx = 0; form.add(new JLabel("Phone:"), g);
        g.gridx = 1; form.add(phoneField, g);
        g.gridx = 2; form.add(new JLabel("Date (DD/MM/YYYY):"), g);
        g.gridx = 3; form.add(dateField, g);

        g.gridy = 2;
        g.gridx = 0; form.add(new JLabel("Link Job (optional):"), g);
        g.gridx = 1; g.gridwidth = 3; form.add(jobCombo, g);
        root.add(form, BorderLayout.NORTH);

        DefaultTableModel itemsModel = new DefaultTableModel(new String[]{"Description", "Amount (₹)"}, 0);
        itemsModel.addRow(new Object[]{"", ""});
        JTable itemsTable = new JTable(itemsModel);
        UiHelpers.styleTable(itemsTable);
        itemsTable.getColumnModel().getColumn(0).setPreferredWidth(460);

        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setBorder(BorderFactory.createTitledBorder("Items (No costs or profit are shown on the PDF)"));
        center.add(new JScrollPane(itemsTable), BorderLayout.CENTER);

        JPanel itemBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton addRowBtn = new JButton("+ Add Line");
        JButton removeRowBtn = new JButton("Remove Line");
        UiHelpers.setLargeFont(addRowBtn, removeRowBtn);
        addRowBtn.addActionListener(e -> itemsModel.addRow(new Object[]{"", ""}));
        removeRowBtn.addActionListener(e -> {
            int r = itemsTable.getSelectedRow();
            if (r >= 0 && itemsModel.getRowCount() > 1) itemsModel.removeRow(r);
        });
        itemBtns.add(addRowBtn);
        itemBtns.add(removeRowBtn);
        center.add(itemBtns, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);

        jobCombo.addActionListener(e -> {
            Job j = (Job) jobCombo.getSelectedItem();
            if (j != null) {
                nameCombo.setSelectedItem(j.getPartyName());
                if (itemsModel.getRowCount() == 1 && itemsModel.getValueAt(0, 0).toString().isBlank()) {
                    String desc = j.getTitle() + (j.getSize() != null && !j.getSize().isBlank() ? " (" + j.getSize() + ")" : "");
                    itemsModel.setValueAt(desc, 0, 0);
                    itemsModel.setValueAt(Money.formatPlain(j.getQuotedAmountPaise()), 0, 1);
                }
            }
        });

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        JButton cancelBtn = new JButton("Cancel");
        JButton savePdfBtn = new JButton("Save & Generate PDF");
        UiHelpers.setLargeFont(cancelBtn, savePdfBtn);
        bottom.add(cancelBtn);
        bottom.add(savePdfBtn);
        root.add(bottom, BorderLayout.SOUTH);

        cancelBtn.addActionListener(e -> dlg.dispose());
        savePdfBtn.addActionListener(e -> {
            if (itemsTable.isEditing()) itemsTable.getCellEditor().stopCellEditing();
            String custName = UiHelpers.getComboText(nameCombo);
            if (custName.isBlank()) {
                UiHelpers.showError(dlg, "Customer Name is required.");
                return;
            }
            try {
                String dateIso = Dates.toIso(dateField.getText());
                List<BillPdfService.LineItem> lineItems = new ArrayList<>();
                for (int i = 0; i < itemsModel.getRowCount(); i++) {
                    String desc = String.valueOf(itemsModel.getValueAt(i, 0)).trim();
                    String amtStr = String.valueOf(itemsModel.getValueAt(i, 1)).trim();
                    if (desc.isBlank() && amtStr.isBlank()) continue;
                    if (desc.isBlank()) {
                        UiHelpers.showError(dlg, "Enter description for row " + (i + 1));
                        return;
                    }
                    long paise = Money.parsePaise(amtStr);
                    lineItems.add(new BillPdfService.LineItem(desc, paise));
                }
                if (lineItems.isEmpty()) {
                    UiHelpers.showError(dlg, "Add at least one item.");
                    return;
                }

                Party party = partyDao.findOrCreate(custName, "Customer");
                Job selectedJob = (Job) jobCombo.getSelectedItem();
                String num = noField.getText().trim().isBlank() ? "1" : noField.getText().trim();

                BillPdfService.BillRequest req = new BillPdfService.BillRequest(
                        kind, num, dateIso, party.getId(), custName, phoneField.getText().trim(),
                        selectedJob == null ? null : selectedJob.getId(), lineItems
                );

                JFileChooser fc = new JFileChooser();
                String prefix = "QUOTATION".equals(kind) ? "Quotation-" : "Bill-";
                fc.setSelectedFile(new File(prefix + num + ".pdf"));
                if (fc.showSaveDialog(dlg) != JFileChooser.APPROVE_OPTION) return;

                Path outPath = fc.getSelectedFile().toPath();
                if (!outPath.toString().toLowerCase().endsWith(".pdf")) {
                    outPath = Path.of(outPath + ".pdf");
                }

                pdfService.saveToDatabase(req);
                pdfService.generatePdf(req, outPath);
                refresh();
                UiHelpers.showInfo(dlg, "Saved PDF to:\n" + outPath);
                dlg.dispose();
            } catch (Exception ex) {
                UiHelpers.showError(dlg, "Error creating PDF: " + ex.getMessage());
            }
        });

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
