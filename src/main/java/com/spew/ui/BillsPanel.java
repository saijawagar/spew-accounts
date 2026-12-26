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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Quotation and Bill generator using the sample designs on pages 5-6 of the spec.
 * - Completed jobs remain available to link for 1 week (7 days) after completion.
 * - Quotations can be created for the same customer for any new/different work.
 * - Saved Bills and Quotations can be reopened, edited (recalculating total), and re-exported.
 */
public class BillsPanel extends JPanel {

    private final Database db;
    private final PartyDao partyDao;
    private final JobDao jobDao;
    private final BillPdfService pdfService;
    private final DefaultTableModel historyModel;
    private final JTable historyTable;
    private final List<Long> savedBillIds = new ArrayList<>();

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

        quotationBtn.addActionListener(e -> openEditor("QUOTATION", null));
        billBtn.addActionListener(e -> openEditor("BILL", null));

        btnPanel.add(quotationBtn);
        btnPanel.add(billBtn);
        add(btnPanel, BorderLayout.NORTH);

        historyModel = new DefaultTableModel(
                new String[]{"Type", "No.", "Date", "Customer", "Total (₹)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        historyTable = new JTable(historyModel);
        UiHelpers.styleTable(historyTable);
        historyTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    editSelectedBill();
                }
            }
        });

        JPanel histPanel = new JPanel(new BorderLayout(6, 6));
        histPanel.setBorder(BorderFactory.createTitledBorder("Saved Quotations & Bills (double-click or select to edit)"));
        histPanel.add(new JScrollPane(historyTable), BorderLayout.CENTER);

        JPanel histActions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton editBtn = new JButton("Edit Selected / Re-generate PDF");
        editBtn.setFont(UiHelpers.FONT_BASE);
        editBtn.addActionListener(e -> editSelectedBill());
        histActions.add(editBtn);
        histPanel.add(histActions, BorderLayout.SOUTH);

        add(histPanel, BorderLayout.CENTER);

        refresh();
    }

    public void refresh() {
        historyModel.setRowCount(0);
        savedBillIds.clear();
        String sql = """
            SELECT b.id, b.kind, b.number, b.date, COALESCE(p.name, ''), COALESCE(SUM(bi.rate_paise * bi.quantity), 0)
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
                savedBillIds.add(rs.getLong(1));
                historyModel.addRow(new Object[]{
                        rs.getString(2),
                        rs.getString(3),
                        Dates.toDisplay(rs.getString(4)),
                        rs.getString(5),
                        Money.format(rs.getLong(6))
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading bills: " + ex.getMessage());
        }
    }

    private void editSelectedBill() {
        int row = historyTable.getSelectedRow();
        if (row < 0 || row >= savedBillIds.size()) {
            UiHelpers.showInfo(this, "Select a saved Quotation or Bill first.");
            return;
        }
        long billId = savedBillIds.get(row);
        try {
            BillPdfService.BillRequest existing = pdfService.loadBill(billId);
            openEditor(existing.kind(), billId);
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Could not load saved bill: " + ex.getMessage());
        }
    }

    private void openEditor(String kind, Long existingBillId) {
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        boolean isEdit = existingBillId != null;
        String titlePrefix = isEdit ? "Edit " : "Create ";
        JDialog dlg = new JDialog(owner, titlePrefix + ("QUOTATION".equals(kind) ? "Quotation PDF" : "Bill PDF"), true);
        dlg.setSize(780, 580);
        dlg.setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        List<String> partyNames = List.of();
        List<Job> jobs = List.of();
        BillPdfService.BillRequest existingReq = null;
        try {
            partyNames = partyDao.findAll().stream().map(Party::getName).toList();
            jobs = jobDao.findAll();
            if (isEdit) {
                existingReq = pdfService.loadBill(existingBillId);
            }
        } catch (SQLException ignored) {}

        JComboBox<String> nameCombo = UiHelpers.createAutocompleteCombo(partyNames);
        JTextField phoneField = new JTextField(14);
        JTextField noField = new JTextField(10);
        JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
        JComboBox<Job> jobCombo = new JComboBox<>();
        jobCombo.addItem(null);

        LocalDate today = LocalDate.now();
        Long existingJobId = existingReq != null ? existingReq.jobId() : null;
        for (Job j : jobs) {
            // Keep completed jobs available for 1 week (7 days) for Bill generation, or if already linked to this bill
            if (j.isVisibleWithinDays(7, today) || (existingJobId != null && j.getId() == existingJobId)) {
                jobCombo.addItem(j);
            }
        }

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
        if (existingReq != null && !existingReq.items().isEmpty()) {
            nameCombo.setSelectedItem(existingReq.customerName());
            phoneField.setText(existingReq.customerPhone());
            noField.setText(existingReq.number());
            dateField.setText(Dates.toDisplay(existingReq.dateIso()));
            if (existingReq.jobId() != null) {
                for (int i = 0; i < jobCombo.getItemCount(); i++) {
                    Job j = jobCombo.getItemAt(i);
                    if (j != null && j.getId() == existingReq.jobId()) {
                        jobCombo.setSelectedIndex(i);
                        break;
                    }
                }
            }
            for (BillPdfService.LineItem it : existingReq.items()) {
                itemsModel.addRow(new Object[]{it.description(), Money.formatPlain(it.amountPaise())});
            }
        } else {
            itemsModel.addRow(new Object[]{"", ""});
        }

        JTable itemsTable = new JTable(itemsModel);
        UiHelpers.styleTable(itemsTable);
        itemsTable.getColumnModel().getColumn(0).setPreferredWidth(460);

        JLabel liveTotalLabel = new JLabel("Total: ₹0.00");
        liveTotalLabel.setFont(UiHelpers.FONT_BOLD);
        liveTotalLabel.setForeground(UiHelpers.ACCENT_BLUE);

        Runnable recalcTotal = () -> {
            long sum = 0;
            for (int i = 0; i < itemsModel.getRowCount(); i++) {
                String amtStr = String.valueOf(itemsModel.getValueAt(i, 1)).trim();
                if (!amtStr.isBlank()) {
                    try {
                        sum += Money.parsePaise(amtStr);
                    } catch (Exception ignored) {}
                }
            }
            liveTotalLabel.setText("Total: " + Money.format(sum) + "   (" + BillPdfService.toIndianWords(sum) + ")");
        };
        itemsModel.addTableModelListener(e -> recalcTotal.run());
        recalcTotal.run();

        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setBorder(BorderFactory.createTitledBorder("Items (No costs or profit are shown on the PDF)"));
        center.add(new JScrollPane(itemsTable), BorderLayout.CENTER);

        JPanel itemBtns = new JPanel(new BorderLayout());
        JPanel leftItemBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton addRowBtn = new JButton("+ Add Line");
        JButton removeRowBtn = new JButton("Remove Line");
        UiHelpers.setLargeFont(addRowBtn, removeRowBtn);
        addRowBtn.addActionListener(e -> itemsModel.addRow(new Object[]{"", ""}));
        removeRowBtn.addActionListener(e -> {
            if (itemsTable.isEditing()) itemsTable.getCellEditor().stopCellEditing();
            int r = itemsTable.getSelectedRow();
            if (r >= 0 && itemsModel.getRowCount() > 1) {
                itemsModel.removeRow(r);
                recalcTotal.run();
            }
        });
        leftItemBtns.add(addRowBtn);
        leftItemBtns.add(removeRowBtn);
        itemBtns.add(leftItemBtns, BorderLayout.WEST);
        itemBtns.add(liveTotalLabel, BorderLayout.EAST);
        center.add(itemBtns, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);

        jobCombo.addActionListener(e -> {
            Job j = (Job) jobCombo.getSelectedItem();
            if (j != null && !isEdit) {
                nameCombo.setSelectedItem(j.getPartyName());
                if (itemsModel.getRowCount() == 1 && itemsModel.getValueAt(0, 0).toString().isBlank()) {
                    String desc = j.getTitle() + (j.getSize() != null && !j.getSize().isBlank() ? " (" + j.getSize() + ")" : "");
                    itemsModel.setValueAt(desc, 0, 0);
                    itemsModel.setValueAt(Money.formatPlain(j.getQuotedAmountPaise()), 0, 1);
                    recalcTotal.run();
                }
            }
        });

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        JButton cancelBtn = new JButton("Cancel");
        JButton saveOnlyBtn = new JButton(isEdit ? "Update & Save" : "Save Only");
        JButton savePdfBtn = new JButton(isEdit ? "Update & Generate PDF" : "Save & Generate PDF");
        UiHelpers.setLargeFont(cancelBtn, saveOnlyBtn, savePdfBtn);
        bottom.add(cancelBtn);
        bottom.add(saveOnlyBtn);
        bottom.add(savePdfBtn);
        root.add(bottom, BorderLayout.SOUTH);

        java.util.function.Consumer<Boolean> saveAction = generatePdf -> {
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
                party.setPhone(phoneField.getText().trim());
                partyDao.update(party);

                Job selectedJob = (Job) jobCombo.getSelectedItem();
                String num = noField.getText().trim().isBlank() ? "1" : noField.getText().trim();

                BillPdfService.BillRequest req = new BillPdfService.BillRequest(
                        kind, num, dateIso, party.getId(), custName, phoneField.getText().trim(),
                        selectedJob == null ? null : selectedJob.getId(), lineItems
                );

                Path outPath = null;
                if (generatePdf) {
                    JFileChooser fc = new JFileChooser();
                    String prefix = "QUOTATION".equals(kind) ? "Quotation-" : "Bill-";
                    fc.setSelectedFile(new File(prefix + num + ".pdf"));
                    if (fc.showSaveDialog(dlg) != JFileChooser.APPROVE_OPTION) return;
                    outPath = fc.getSelectedFile().toPath();
                    if (!outPath.toString().toLowerCase().endsWith(".pdf")) {
                        outPath = Path.of(outPath + ".pdf");
                    }
                }

                if (isEdit) {
                    pdfService.updateInDatabase(existingBillId, req);
                } else {
                    pdfService.saveToDatabase(req);
                }

                if (outPath != null) {
                    pdfService.generatePdf(req, outPath);
                    UiHelpers.showInfo(dlg, "Saved PDF to:\n" + outPath);
                } else {
                    UiHelpers.showInfo(dlg, "Saved changes.");
                }
                refresh();
                dlg.dispose();
            } catch (Exception ex) {
                UiHelpers.showError(dlg, "Error saving: " + ex.getMessage());
            }
        };

        cancelBtn.addActionListener(e -> dlg.dispose());
        saveOnlyBtn.addActionListener(e -> saveAction.accept(false));
        savePdfBtn.addActionListener(e -> saveAction.accept(true));

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
