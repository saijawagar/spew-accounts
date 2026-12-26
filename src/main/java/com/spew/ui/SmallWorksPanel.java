package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.SmallWorkDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.SmallWork;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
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

/**
 * Quick jobs of 1-2 hours done with leftover material, kept apart from the Jobs screen.
 * Profit = amount received - optional product cost.
 */
public class SmallWorksPanel extends JPanel {

    private final AccountDao accountDao;
    private final SmallWorkDao smallWorkDao;
    private final Runnable onDataChanged;

    private final JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
    private final JTextField descField = new JTextField(22);
    private final JTextField receivedField = new JTextField(10);
    private final JTextField costField = new JTextField("0", 10);
    private final JTextField customerField = new JTextField(14);
    private final JComboBox<AccountType> accountCombo = new JComboBox<>(AccountType.values());

    private final DefaultTableModel model;
    private final JTable table;
    private List<SmallWork> items = new ArrayList<>();

    public SmallWorksPanel(AccountDao accountDao, SmallWorkDao smallWorkDao, Runnable onDataChanged) {
        this.accountDao = accountDao;
        this.smallWorkDao = smallWorkDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Quick Small Work (1–2 hr job with leftover material)"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;
        UiHelpers.setLargeFont(dateField, descField, receivedField, costField, customerField, accountCombo);

        g.gridx = 0; g.gridy = 0; form.add(new JLabel("Date:"), g);
        g.gridx = 1; form.add(dateField, g);
        g.gridx = 2; form.add(new JLabel("What the work was *:"), g);
        g.gridx = 3; g.weightx = 1; form.add(descField, g);
        g.gridx = 4; g.weightx = 0; form.add(new JLabel("Amount Received (₹) *:"), g);
        g.gridx = 5; form.add(receivedField, g);

        g.gridy = 1;
        g.gridx = 0; form.add(new JLabel("Product Cost (₹):"), g);
        g.gridx = 1; form.add(costField, g);
        g.gridx = 2; form.add(new JLabel("Customer (optional):"), g);
        g.gridx = 3; form.add(customerField, g);
        g.gridx = 4; form.add(new JLabel("Into:"), g);
        g.gridx = 5; form.add(accountCombo, g);

        JButton addBtn = new JButton("Save Small Work");
        addBtn.setFont(UiHelpers.FONT_BOLD);
        g.gridy = 2; g.gridx = 5;
        form.add(addBtn, g);
        add(form, BorderLayout.NORTH);

        model = new DefaultTableModel(
                new String[]{"Date", "Work Description", "Customer", "Into", "Received", "Product Cost", "Profit"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        UiHelpers.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton delBtn = new JButton("Delete Selected");
        delBtn.setFont(UiHelpers.FONT_BASE);
        bottom.add(delBtn);
        add(bottom, BorderLayout.SOUTH);

        addBtn.addActionListener(e -> saveSmallWork());
        receivedField.addActionListener(e -> saveSmallWork());
        delBtn.addActionListener(e -> deleteSelected());
    }

    public void refresh() {
        try {
            items = smallWorkDao.findAll();
            model.setRowCount(0);
            for (SmallWork sw : items) {
                model.addRow(new Object[]{
                        Dates.toDisplay(sw.getDate()),
                        sw.getDescription(),
                        sw.getCustomerName(),
                        sw.getAccountName(),
                        Money.format(sw.getAmountReceivedPaise()),
                        Money.format(sw.getProductCostPaise()),
                        Money.format(sw.getProfitPaise())
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading small works: " + ex.getMessage());
        }
    }

    private void saveSmallWork() {
        if (descField.getText().isBlank()) {
            UiHelpers.showError(this, "Please describe what the work was.");
            return;
        }
        try {
            String dateIso = Dates.toIso(dateField.getText());
            long received = Money.parsePaise(receivedField.getText());
            if (received <= 0) {
                UiHelpers.showError(this, "Amount received must be greater than zero.");
                return;
            }
            long cost = costField.getText().isBlank() ? 0L : Money.parsePaise(costField.getText());
            AccountType type = (AccountType) accountCombo.getSelectedItem();
            Account acc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, type);

            SmallWork sw = new SmallWork();
            sw.setDate(dateIso);
            sw.setDescription(descField.getText());
            sw.setAmountReceivedPaise(received);
            sw.setProductCostPaise(cost);
            sw.setCustomerName(customerField.getText());
            sw.setAccountId(acc.getId());
            smallWorkDao.insert(sw);

            descField.setText("");
            receivedField.setText("");
            costField.setText("0");
            customerField.setText("");
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not save small work: " + ex.getMessage());
        }
    }

    private void deleteSelected() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= items.size()) return;
        SmallWork sw = items.get(row);
        if (!UiHelpers.confirmDelete(this, sw.getDescription())) return;
        try {
            smallWorkDao.delete(sw.getId());
            refresh();
            onDataChanged.run();
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Delete failed: " + ex.getMessage());
        }
    }
}
