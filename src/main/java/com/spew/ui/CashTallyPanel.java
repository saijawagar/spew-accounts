package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.BalanceCorrection;
import com.spew.model.CashCount;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.time.LocalDateTime;

public class CashTallyPanel extends JPanel {

    private final AccountDao accountDao;
    private final Runnable onDataChanged;
    private Workspace currentWorkspace = Workspace.OFFICE;
    private long expectedCashPaise = 0;

    private final JLabel expectedLabel = new JLabel("₹0.00");
    private final JLabel differenceLabel = new JLabel("₹0.00");
    private final JTextField countedField = new JTextField(12);
    private final JTextField noteField = new JTextField(20);

    private final DefaultTableModel tallyHistoryModel;
    private final DefaultTableModel correctionHistoryModel;

    public CashTallyPanel(AccountDao accountDao, Runnable onDataChanged) {
        this.accountDao = accountDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel topPanel = new JPanel(new BorderLayout(10, 10));
        JPanel kpi = new JPanel(new GridLayout(1, 2, 12, 12));
        kpi.add(UiHelpers.createKpiCard("Expected Cash (Should Be)", expectedLabel, UiHelpers.ACCENT_BLUE));
        kpi.add(UiHelpers.createKpiCard("Difference (Counted - Expected)", differenceLabel, UiHelpers.ACCENT_AMBER));
        topPanel.add(kpi, BorderLayout.NORTH);

        JPanel entryBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        entryBar.setBorder(BorderFactory.createTitledBorder("Count Today's Cash"));
        UiHelpers.setLargeFont(countedField, noteField);
        JButton saveTallyBtn = new JButton("Save Cash Tally");
        JButton correctBalBtn = new JButton("Correct Balance");
        UiHelpers.setLargeFont(saveTallyBtn, correctBalBtn);

        entryBar.add(new JLabel("Counted Cash (₹):"));
        entryBar.add(countedField);
        entryBar.add(new JLabel("Note:"));
        entryBar.add(noteField);
        entryBar.add(saveTallyBtn);
        entryBar.add(correctBalBtn);
        for (var c : entryBar.getComponents()) c.setFont(UiHelpers.FONT_BASE);
        topPanel.add(entryBar, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);

        tallyHistoryModel = new DefaultTableModel(
                new String[]{"Date", "Expected", "Counted", "Difference", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tallyTable = new JTable(tallyHistoryModel);
        UiHelpers.styleTable(tallyTable);

        correctionHistoryModel = new DefaultTableModel(
                new String[]{"Date & Time", "Account", "Old Amount", "New Amount", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable corrTable = new JTable(correctionHistoryModel);
        UiHelpers.styleTable(corrTable);

        JPanel tables = new JPanel(new GridLayout(1, 2, 12, 12));
        JPanel p1 = new JPanel(new BorderLayout());
        p1.setBorder(BorderFactory.createTitledBorder("Cash Tally History"));
        p1.add(new JScrollPane(tallyTable), BorderLayout.CENTER);
        JPanel p2 = new JPanel(new BorderLayout());
        p2.setBorder(BorderFactory.createTitledBorder("Balance Correction Log (Never Overwritten)"));
        p2.add(new JScrollPane(corrTable), BorderLayout.CENTER);
        tables.add(p1);
        tables.add(p2);
        add(tables, BorderLayout.CENTER);

        countedField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { updateLiveDiff(); }
            @Override public void removeUpdate(DocumentEvent e) { updateLiveDiff(); }
            @Override public void changedUpdate(DocumentEvent e) { updateLiveDiff(); }
        });

        saveTallyBtn.addActionListener(e -> saveTally());
        correctBalBtn.addActionListener(e -> openCorrectBalanceDialog());
    }

    public void refresh(Workspace ws) {
        this.currentWorkspace = ws;
        try {
            Account cashAcc = accountDao.findByWorkspaceAndType(ws, AccountType.CASH);
            expectedCashPaise = accountDao.getCalculatedBalance(cashAcc.getId());
            expectedLabel.setText(Money.format(expectedCashPaise));
            updateLiveDiff();

            tallyHistoryModel.setRowCount(0);
            for (CashCount cc : accountDao.getCashCounts(ws)) {
                tallyHistoryModel.addRow(new Object[]{
                        Dates.toDisplay(cc.getDate()),
                        Money.format(cc.getExpectedAmountPaise()),
                        Money.format(cc.getCountedAmountPaise()),
                        Money.format(cc.getDifferencePaise()),
                        cc.getNote()
                });
            }

            correctionHistoryModel.setRowCount(0);
            for (BalanceCorrection bc : accountDao.getBalanceCorrections(ws)) {
                String dt = bc.getDateTime();
                try {
                    dt = Dates.toDisplayDateTime(LocalDateTime.parse(bc.getDateTime()));
                } catch (Exception ignored) {
                }
                correctionHistoryModel.addRow(new Object[]{
                        dt,
                        bc.getAccountName(),
                        Money.format(bc.getOldAmountPaise()),
                        Money.format(bc.getNewAmountPaise()),
                        bc.getNote()
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading Cash Tally: " + ex.getMessage());
        }
    }

    private void updateLiveDiff() {
        try {
            if (countedField.getText().isBlank()) {
                differenceLabel.setText("₹0.00");
                differenceLabel.setForeground(UiHelpers.ACCENT_BLUE);
                return;
            }
            long counted = Money.parsePaise(countedField.getText());
            long diff = counted - expectedCashPaise;
            differenceLabel.setText(Money.format(diff));
            if (diff == 0) {
                differenceLabel.setForeground(UiHelpers.ACCENT_GREEN);
            } else {
                differenceLabel.setForeground(UiHelpers.ACCENT_RED);
            }
        } catch (IllegalArgumentException ex) {
            differenceLabel.setText("Invalid");
            differenceLabel.setForeground(UiHelpers.ACCENT_RED);
        }
    }

    private void saveTally() {
        try {
            long counted = Money.parsePaise(countedField.getText());
            Account cashAcc = accountDao.findByWorkspaceAndType(currentWorkspace, AccountType.CASH);
            accountDao.saveCashCount(Dates.todayIso(), cashAcc.getId(), expectedCashPaise, counted, noteField.getText());
            countedField.setText("");
            noteField.setText("");
            refresh(currentWorkspace);
            onDataChanged.run();
        } catch (IllegalArgumentException ex) {
            UiHelpers.showError(this, "Please enter a valid counted cash amount.");
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Database error: " + ex.getMessage());
        }
    }

    private void openCorrectBalanceDialog() {
        JComboBox<AccountType> accCombo = new JComboBox<>(AccountType.values());
        JTextField newAmtField = new JTextField(12);
        JTextField corrNoteField = new JTextField(20);
        JPanel p = new JPanel(new GridLayout(3, 2, 8, 8));
        p.add(new JLabel("Account:")); p.add(accCombo);
        p.add(new JLabel("New Correct Balance (₹):")); p.add(newAmtField);
        p.add(new JLabel("Reason / Note:")); p.add(corrNoteField);

        int res = JOptionPane.showConfirmDialog(this, p, "Correct Balance (Adds Audit Log)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;

        try {
            long newPaise = Money.parsePaise(newAmtField.getText());
            AccountType type = (AccountType) accCombo.getSelectedItem();
            Account acc = accountDao.findByWorkspaceAndType(currentWorkspace, type);
            accountDao.addBalanceCorrection(acc.getId(), newPaise, corrNoteField.getText());
            refresh(currentWorkspace);
            onDataChanged.run();
        } catch (IllegalArgumentException ex) {
            UiHelpers.showError(this, "Invalid amount entered.");
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Database error: " + ex.getMessage());
        }
    }
}
