package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.CategoryDao;
import com.spew.dao.EntryDao;
import com.spew.dao.JobDao;
import com.spew.dao.PartyDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.Category;
import com.spew.model.CostKind;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.Job;
import com.spew.model.PaidFrom;
import com.spew.model.Party;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class DayBookPanel extends JPanel {

    private final AccountDao accountDao;
    private final EntryDao entryDao;
    private final PartyDao partyDao;
    private final CategoryDao categoryDao;
    private final JobDao jobDao;
    private final Runnable onDataChanged;

    private Workspace currentWorkspace = Workspace.OFFICE;
    private PaidFrom lastPaidFrom = PaidFrom.CASH_IN_HAND;
    private Job lastJob = null;
    private Long editingEntryId = null;

    private final JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
    private final JComboBox<String> partyCombo = UiHelpers.createAutocompleteCombo(List.of());
    private final JComboBox<String> categoryCombo = UiHelpers.createAutocompleteCombo(List.of());
    private final JComboBox<Direction> directionCombo = new JComboBox<>(Direction.values());
    private final JComboBox<PaidFrom> paidFromCombo = new JComboBox<>(PaidFrom.values());
    private final JComboBox<JobItem> jobCombo = new JComboBox<>();
    private final JTextField amountField = new JTextField(10);
    private final JTextField workersField = new JTextField(4);
    private final JTextField reasonField = new JTextField(20);
    private final JCheckBox faultyCheck = new JCheckBox("Faulty / Replaced");
    private final JCheckBox takenForHomeCheck = new JCheckBox("Taken for Home");
    private final JButton saveBtn = new JButton("Add Entry");
    private final JButton cancelEditBtn = new JButton("Cancel Edit");

    private final DefaultTableModel tableModel;
    private final JTable table;
    private List<Entry> currentEntries = new ArrayList<>();

    private record JobItem(Job job) {
        @Override public String toString() {
            return job == null ? "(No Job / General)" : job.toString();
        }
    }

    public DayBookPanel(AccountDao accountDao, EntryDao entryDao, PartyDao partyDao,
                        CategoryDao categoryDao, JobDao jobDao, Runnable onDataChanged) {
        this.accountDao = accountDao;
        this.entryDao = entryDao;
        this.partyDao = partyDao;
        this.categoryDao = categoryDao;
        this.jobDao = jobDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createTitledBorder("Quick Entry (Amount & What it was for are compulsory)"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        UiHelpers.setLargeFont(dateField, directionCombo, paidFromCombo, jobCombo, amountField,
                workersField, reasonField, faultyCheck, takenForHomeCheck, saveBtn, cancelEditBtn);
        directionCombo.setSelectedItem(Direction.OUT);

        int r = 0;
        g.gridx = 0; g.gridy = r; formPanel.add(new JLabel("Date:"), g);
        g.gridx = 1; formPanel.add(dateField, g);
        g.gridx = 2; formPanel.add(new JLabel("Name / Party:"), g);
        g.gridx = 3; g.weightx = 1; formPanel.add(partyCombo, g);
        g.gridx = 4; g.weightx = 0; formPanel.add(new JLabel("What for *:"), g);
        g.gridx = 5; g.weightx = 1; formPanel.add(categoryCombo, g);

        r++;
        g.weightx = 0;
        g.gridx = 0; g.gridy = r; formPanel.add(new JLabel("In / Out:"), g);
        g.gridx = 1; formPanel.add(directionCombo, g);
        g.gridx = 2; formPanel.add(new JLabel("Paid From:"), g);
        g.gridx = 3; formPanel.add(paidFromCombo, g);
        g.gridx = 4; formPanel.add(new JLabel("Amount (₹) *:"), g);
        g.gridx = 5; formPanel.add(amountField, g);

        r++;
        g.gridx = 0; g.gridy = r; formPanel.add(new JLabel("Job:"), g);
        g.gridx = 1; g.gridwidth = 2; formPanel.add(jobCombo, g);
        g.gridwidth = 1;
        g.gridx = 3;
        JPanel optRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        optRow.add(new JLabel("Workers:"));
        optRow.add(workersField);
        optRow.add(faultyCheck);
        optRow.add(takenForHomeCheck);
        formPanel.add(optRow, g);
        g.gridx = 4; formPanel.add(new JLabel("Reason:"), g);
        g.gridx = 5; formPanel.add(reasonField, g);

        r++;
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        cancelEditBtn.setVisible(false);
        btnRow.add(cancelEditBtn);
        btnRow.add(saveBtn);
        g.gridx = 0; g.gridy = r; g.gridwidth = 6;
        formPanel.add(btnRow, g);

        add(formPanel, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"Date", "Name", "What For", "Job", "In/Out", "Paid From", "Amount", "Reason"}, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        table = new JTable(tableModel);
        UiHelpers.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton editBtn = new JButton("Edit Selected");
        JButton deleteBtn = new JButton("Delete Selected");
        UiHelpers.setLargeFont(editBtn, deleteBtn);
        actionBar.add(editBtn);
        actionBar.add(deleteBtn);
        add(actionBar, BorderLayout.SOUTH);

        saveBtn.addActionListener(e -> saveEntry());
        amountField.addActionListener(e -> saveEntry());
        reasonField.addActionListener(e -> saveEntry());
        cancelEditBtn.addActionListener(e -> clearForm());
        editBtn.addActionListener(e -> loadSelectedForEdit());
        deleteBtn.addActionListener(e -> deleteSelected());
    }

    public void refresh(Workspace ws) {
        this.currentWorkspace = ws;
        jobCombo.setEnabled(ws == Workspace.OFFICE);
        takenForHomeCheck.setVisible(ws == Workspace.OFFICE);
        faultyCheck.setVisible(ws == Workspace.OFFICE);
        workersField.setEnabled(ws == Workspace.OFFICE);

        try {
            List<String> partyNames = partyDao.findAll().stream().map(Party::getName).toList();
            UiHelpers.refreshComboItems(partyCombo, partyNames);

            List<String> catNames = categoryDao.findByWorkspace(ws).stream().map(Category::getName).toList();
            UiHelpers.refreshComboItems(categoryCombo, catNames);

            jobCombo.removeAllItems();
            jobCombo.addItem(new JobItem(null));
            if (ws == Workspace.OFFICE) {
                java.time.LocalDate today = java.time.LocalDate.now();
                for (Job j : jobDao.findAll()) {
                    if (j.isVisibleWithinDays(2, today)) {
                        jobCombo.addItem(new JobItem(j));
                    }
                }
                if (lastJob != null) {
                    for (int i = 0; i < jobCombo.getItemCount(); i++) {
                        Job j = jobCombo.getItemAt(i).job();
                        if (j != null && j.getId() == lastJob.getId()) {
                            jobCombo.setSelectedIndex(i);
                            break;
                        }
                    }
                }
            }
            paidFromCombo.setSelectedItem(lastPaidFrom);

            currentEntries = entryDao.findByWorkspace(ws);
            tableModel.setRowCount(0);
            for (Entry e : currentEntries) {
                String reason = e.getReason() == null ? "" : e.getReason();
                if (e.isFaultyOrReplaced()) reason = "[FAULTY/REPLACED] " + reason;
                if (e.isTakenForHome()) reason = "[TAKEN FOR HOME] " + reason;
                if (e.getWorkersCount() != null) reason = "(" + e.getWorkersCount() + " workers) " + reason;
                tableModel.addRow(new Object[]{
                        Dates.toDisplay(e.getDate()),
                        e.getPartyName(),
                        e.getCategoryName(),
                        e.getJobTitle(),
                        e.getDirection().getLabel(),
                        e.getPaidFrom().getLabel(),
                        Money.format(e.getAmountPaise()),
                        reason.trim()
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading Day Book: " + ex.getMessage());
        }
    }

    private void saveEntry() {
        String dateIso;
        try {
            dateIso = Dates.toIso(dateField.getText());
        } catch (IllegalArgumentException ex) {
            UiHelpers.showError(this, ex.getMessage());
            return;
        }

        String catText = UiHelpers.getComboText(categoryCombo);
        if (catText.isBlank()) {
            UiHelpers.showError(this, "Please enter 'What for' (category).");
            return;
        }

        long amountPaise;
        try {
            amountPaise = Money.parsePaise(amountField.getText());
            if (amountPaise <= 0) {
                UiHelpers.showError(this, "Amount must be greater than zero.");
                return;
            }
        } catch (IllegalArgumentException ex) {
            UiHelpers.showError(this, "Invalid amount: " + amountField.getText());
            return;
        }

        Integer workers = null;
        if (!workersField.getText().isBlank()) {
            try {
                workers = Integer.parseInt(workersField.getText().trim());
            } catch (NumberFormatException ex) {
                UiHelpers.showError(this, "Workers must be a whole number.");
                return;
            }
        }

        try {
            Workspace targetWs = currentWorkspace;
            JobItem selectedJobItem = (JobItem) jobCombo.getSelectedItem();
            Job selectedJob = selectedJobItem != null ? selectedJobItem.job() : null;
            boolean isGeneral = false;

            // Spec rule: Fuel has 3 choices: specific job, General (regular work), or Personal (goes to Family log)
            if (currentWorkspace == Workspace.OFFICE && catText.equalsIgnoreCase("Fuel") && editingEntryId == null) {
                String[] options = {"Specific Job", "General (Regular Work)", "Personal (Family Log)"};
                int choice = JOptionPane.showOptionDialog(
                        this,
                        "Where is this Fuel spend for?",
                        "Fuel Choice",
                        JOptionPane.DEFAULT_OPTION,
                        JOptionPane.QUESTION_MESSAGE,
                        null,
                        options,
                        selectedJob != null ? options[0] : options[1]
                );
                if (choice == JOptionPane.CLOSED_OPTION) return;
                if (choice == 1) {
                    selectedJob = null;
                    isGeneral = true;
                } else if (choice == 2) {
                    targetWs = Workspace.FAMILY;
                    selectedJob = null;
                    catText = "Fuel (Personal)";
                }
            }

            String partyText = UiHelpers.getComboText(partyCombo);
            Party party = partyText.isBlank() ? null : partyDao.findOrCreate(partyText, "Customer");
            Category category = categoryDao.findOrCreate(catText, targetWs);

            PaidFrom pf = (PaidFrom) paidFromCombo.getSelectedItem();
            if (pf == null) pf = PaidFrom.CASH_IN_HAND;
            AccountType accType = (pf == PaidFrom.BANK_SAVINGS) ? AccountType.BANK : AccountType.CASH;
            Account account = accountDao.findByWorkspaceAndType(targetWs, accType);

            Direction dir = (Direction) directionCombo.getSelectedItem();
            if (dir == null) dir = Direction.OUT;

            Entry entry = new Entry();
            entry.setDate(dateIso);
            entry.setWorkspace(targetWs);
            entry.setPartyId(party == null ? null : party.getId());
            entry.setCategoryId(category.getId());
            entry.setCategoryName(category.getName());
            entry.setJobId(targetWs == Workspace.OFFICE && selectedJob != null ? selectedJob.getId() : null);
            entry.setAccountId(account.getId());
            entry.setPaidFrom(pf);
            entry.setDirection(dir);
            entry.setAmountPaise(amountPaise);
            entry.setReason(reasonField.getText());
            entry.setWorkersCount(workers);
            entry.setFaultyOrReplaced(faultyCheck.isSelected());
            entry.setTakenForHome(takenForHomeCheck.isSelected());

            CostKind ck = category.getCostKind();
            if (entry.getJobId() != null && dir == Direction.OUT && ck == null && !entry.isTakenForHome()) {
                ck = CostKind.MISCELLANEOUS;
            }
            entry.setCostKind(ck);
            entry.setGeneralExpense(isGeneral || (targetWs == Workspace.OFFICE && entry.getJobId() == null
                    && dir == Direction.OUT && !entry.isTakenForHome() && category.isGeneralExpense()));

            if (editingEntryId != null) {
                entry.setId(editingEntryId);
                entryDao.update(entry);
            } else {
                entryDao.insert(entry);
                // If Taken for Home in Office, also record a matching receipt in Family Cash/Bank so Family stays accurate
                if (currentWorkspace == Workspace.OFFICE && entry.isTakenForHome() && dir == Direction.OUT) {
                    Account famAcc = accountDao.findByWorkspaceAndType(Workspace.FAMILY, accType);
                    Category famCat = categoryDao.findOrCreate("Taken from shop", Workspace.FAMILY);
                    Entry famEntry = new Entry();
                    famEntry.setDate(dateIso);
                    famEntry.setWorkspace(Workspace.FAMILY);
                    famEntry.setCategoryId(famCat.getId());
                    famEntry.setCategoryName(famCat.getName());
                    famEntry.setAccountId(famAcc.getId());
                    famEntry.setPaidFrom(pf);
                    famEntry.setDirection(Direction.IN);
                    famEntry.setAmountPaise(amountPaise);
                    famEntry.setReason("From Office: " + (reasonField.getText() == null ? "" : reasonField.getText()));
                    entryDao.insert(famEntry);
                }
            }

            lastPaidFrom = pf;
            if (currentWorkspace == Workspace.OFFICE) {
                lastJob = selectedJob;
            }

            clearForm();
            refresh(currentWorkspace);
            onDataChanged.run();
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Database error: " + ex.getMessage());
        }
    }

    private void loadSelectedForEdit() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= currentEntries.size()) {
            UiHelpers.showInfo(this, "Please select an entry row first.");
            return;
        }
        Entry e = currentEntries.get(row);
        editingEntryId = e.getId();
        dateField.setText(Dates.toDisplay(e.getDate()));
        partyCombo.setSelectedItem(e.getPartyName() == null ? "" : e.getPartyName());
        categoryCombo.setSelectedItem(e.getCategoryName());
        directionCombo.setSelectedItem(e.getDirection());
        paidFromCombo.setSelectedItem(e.getPaidFrom());
        amountField.setText(Money.formatPlain(e.getAmountPaise()));
        workersField.setText(e.getWorkersCount() == null ? "" : String.valueOf(e.getWorkersCount()));
        reasonField.setText(e.getReason() == null ? "" : e.getReason());
        faultyCheck.setSelected(e.isFaultyOrReplaced());
        takenForHomeCheck.setSelected(e.isTakenForHome());
        if (e.getJobId() != null) {
            for (int i = 0; i < jobCombo.getItemCount(); i++) {
                Job j = jobCombo.getItemAt(i).job();
                if (j != null && j.getId() == e.getJobId()) {
                    jobCombo.setSelectedIndex(i);
                    break;
                }
            }
        } else {
            jobCombo.setSelectedIndex(0);
        }
        saveBtn.setText("Update Entry");
        cancelEditBtn.setVisible(true);
    }

    private void deleteSelected() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= currentEntries.size()) {
            UiHelpers.showInfo(this, "Please select an entry row to delete.");
            return;
        }
        Entry e = currentEntries.get(row);
        if (!UiHelpers.confirmDelete(this, e.getCategoryName() + " (" + Money.format(e.getAmountPaise()) + ")")) {
            return;
        }
        try {
            entryDao.delete(e.getId());
            clearForm();
            refresh(currentWorkspace);
            onDataChanged.run();
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Delete failed: " + ex.getMessage());
        }
    }

    private void clearForm() {
        editingEntryId = null;
        dateField.setText(Dates.todayDisplay());
        partyCombo.setSelectedItem("");
        categoryCombo.setSelectedItem("");
        amountField.setText("");
        workersField.setText("");
        reasonField.setText("");
        faultyCheck.setSelected(false);
        takenForHomeCheck.setSelected(false);
        saveBtn.setText("Add Entry");
        cancelEditBtn.setVisible(false);
        amountField.requestFocusInWindow();
    }
}
