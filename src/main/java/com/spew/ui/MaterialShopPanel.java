package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.JobDao;
import com.spew.dao.MaterialShopDao;
import com.spew.dao.PartyDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.Job;
import com.spew.model.PaidFrom;
import com.spew.model.Party;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Office-only screen for tracking raw material shop bills, separate Amount Paid,
 * and Balance to Pay columns.
 */
public class MaterialShopPanel extends JPanel {

    private final AccountDao accountDao;
    private final MaterialShopDao shopDao;
    private final PartyDao partyDao;
    private final JobDao jobDao;
    private final Runnable onDataChanged;

    private final JLabel totalBilledLabel = new JLabel("₹0.00");
    private final JLabel totalPaidLabel = new JLabel("₹0.00");
    private final JLabel totalBalanceLabel = new JLabel("₹0.00");

    private final DefaultListModel<MaterialShopDao.ShopSummary> shopListModel = new DefaultListModel<>();
    private final JList<MaterialShopDao.ShopSummary> shopList = new JList<>(shopListModel);

    private final JLabel shopHeaderLabel = new JLabel("Select a raw material shop");
    private final DefaultTableModel txModel;
    private final JTable txTable;

    private List<MaterialShopDao.ShopSummary> summaries = new ArrayList<>();
    private List<MaterialShopDao.ShopTx> currentTxs = new ArrayList<>();

    public MaterialShopPanel(AccountDao accountDao, MaterialShopDao shopDao, PartyDao partyDao,
                             JobDao jobDao, Runnable onDataChanged) {
        this.accountDao = accountDao;
        this.shopDao = shopDao;
        this.partyDao = partyDao;
        this.jobDao = jobDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel kpis = new JPanel(new GridLayout(1, 3, 12, 12));
        kpis.add(UiHelpers.createKpiCard("Total Shop Bills", totalBilledLabel, UiHelpers.ACCENT_BLUE));
        kpis.add(UiHelpers.createKpiCard("Amount Paid to Shops", totalPaidLabel, UiHelpers.ACCENT_GREEN));
        kpis.add(UiHelpers.createKpiCard("Balance to Pay", totalBalanceLabel, UiHelpers.ACCENT_RED));
        add(kpis, BorderLayout.NORTH);

        shopList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        shopList.setFixedCellHeight(48);
        shopList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof MaterialShopDao.ShopSummary s) {
                    lbl.setText("  " + s.shopName() + "   (Due: " + Money.format(s.balanceToPayPaise()) + ")");
                    lbl.setFont(UiHelpers.FONT_BOLD);
                }
                return lbl;
            }
        });
        JScrollPane leftScroll = new JScrollPane(shopList);
        leftScroll.setPreferredSize(new Dimension(290, 480));

        JPanel rightPane = new JPanel(new BorderLayout(8, 8));
        JPanel topRight = new JPanel(new BorderLayout(8, 8));
        shopHeaderLabel.setFont(UiHelpers.FONT_BOLD);
        topRight.add(shopHeaderLabel, BorderLayout.NORTH);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JButton addBillBtn = new JButton("+ Add Shop Bill");
        JButton payShopBtn = new JButton("+ Pay Shop");
        JButton delBtn = new JButton("Delete Selected");
        UiHelpers.setLargeFont(addBillBtn, payShopBtn, delBtn);
        btnRow.add(addBillBtn);
        btnRow.add(payShopBtn);
        btnRow.add(delBtn);
        topRight.add(btnRow, BorderLayout.SOUTH);
        rightPane.add(topRight, BorderLayout.NORTH);

        txModel = new DefaultTableModel(
                new String[]{"Date", "Bill Amount (₹)", "Amount Paid (₹)", "Balance (₹)", "Paid From", "Job", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        txTable = new JTable(txModel);
        UiHelpers.styleTable(txTable);
        rightPane.add(new JScrollPane(txTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftScroll, rightPane);
        split.setDividerLocation(290);
        add(split, BorderLayout.CENTER);

        shopList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedShop();
            }
        });

        addBillBtn.addActionListener(e -> openAddBillDialog());
        payShopBtn.addActionListener(e -> openPayShopDialog());
        delBtn.addActionListener(e -> deleteSelected());
    }

    public void refresh() {
        try {
            MaterialShopDao.ShopSummary prev = shopList.getSelectedValue();
            Long prevId = prev != null ? prev.partyId() : null;

            summaries = shopDao.getShopSummaries();
            shopListModel.clear();
            long billed = 0, paid = 0;
            int selectIdx = -1;

            for (int i = 0; i < summaries.size(); i++) {
                MaterialShopDao.ShopSummary s = summaries.get(i);
                shopListModel.addElement(s);
                billed += s.totalBilledPaise();
                paid += s.totalPaidPaise();
                if (prevId != null && s.partyId() == prevId) {
                    selectIdx = i;
                }
            }

            totalBilledLabel.setText(Money.format(billed));
            totalPaidLabel.setText(Money.format(paid));
            totalBalanceLabel.setText(Money.format(billed - paid));

            if (!summaries.isEmpty()) {
                shopList.setSelectedIndex(selectIdx >= 0 ? selectIdx : 0);
            } else {
                loadSelectedShop();
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading material shops: " + ex.getMessage());
        }
    }

    private void loadSelectedShop() {
        txModel.setRowCount(0);
        currentTxs = List.of();
        MaterialShopDao.ShopSummary s = shopList.getSelectedValue();
        if (s == null) {
            shopHeaderLabel.setText("Add a Shop Bill or Payment to begin");
            return;
        }
        shopHeaderLabel.setText(s.shopName()
                + "   |   Billed: " + Money.format(s.totalBilledPaise())
                + "   |   Amount Paid: " + Money.format(s.totalPaidPaise())
                + "   |   Balance to Pay: " + Money.format(s.balanceToPayPaise()));

        try {
            currentTxs = shopDao.getShopTransactions(s.partyId());
            // Compute running balance oldest-to-newest, then display newest-first
            long[] runningBalances = new long[currentTxs.size()];
            long bal = 0;
            for (int i = currentTxs.size() - 1; i >= 0; i--) {
                MaterialShopDao.ShopTx tx = currentTxs.get(i);
                if ("BILL".equals(tx.txType())) {
                    bal += tx.amountPaise();
                } else {
                    bal -= tx.amountPaise();
                }
                runningBalances[i] = bal;
            }

            for (int i = 0; i < currentTxs.size(); i++) {
                MaterialShopDao.ShopTx tx = currentTxs.get(i);
                boolean isBill = "BILL".equals(tx.txType());
                txModel.addRow(new Object[]{
                        Dates.toDisplay(tx.dateIso()),
                        isBill ? Money.format(tx.amountPaise()) : "—",
                        isBill ? "—" : Money.format(tx.amountPaise()),
                        Money.format(runningBalances[i]),
                        tx.paidFromLabel(),
                        tx.jobTitle(),
                        tx.note()
                });
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading shop transactions: " + ex.getMessage());
        }
    }

    private void openAddBillDialog() {
        try {
            List<String> shopNames = summaries.stream().map(MaterialShopDao.ShopSummary::shopName).toList();
            JComboBox<String> shopCombo = UiHelpers.createAutocompleteCombo(shopNames);
            MaterialShopDao.ShopSummary selected = shopList.getSelectedValue();
            if (selected != null) {
                shopCombo.setSelectedItem(selected.shopName());
            }

            JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
            JTextField billAmtField = new JTextField(10);
            JTextField paidNowField = new JTextField("0", 10);
            JComboBox<PaidFrom> paidFromCombo = new JComboBox<>(PaidFrom.values());
            JComboBox<Job> jobCombo = new JComboBox<>();
            jobCombo.addItem(null);
            for (Job j : jobDao.findAll()) jobCombo.addItem(j);
            JTextField noteField = new JTextField(18);

            JPanel p = new JPanel(new GridLayout(7, 2, 8, 8));
            p.add(new JLabel("Shop Name *:")); p.add(shopCombo);
            p.add(new JLabel("Date (DD/MM/YYYY):")); p.add(dateField);
            p.add(new JLabel("Total Bill Amount (₹) *:")); p.add(billAmtField);
            p.add(new JLabel("Amount Paid Now (₹):")); p.add(paidNowField);
            p.add(new JLabel("Paid From (if paid > 0):")); p.add(paidFromCombo);
            p.add(new JLabel("Job (optional):")); p.add(jobCombo);
            p.add(new JLabel("Note / Bill No.:")); p.add(noteField);

            int res = JOptionPane.showConfirmDialog(this, p, "Add Raw Material Shop Bill",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;

            String shopName = UiHelpers.getComboText(shopCombo);
            if (shopName.isBlank()) {
                UiHelpers.showError(this, "Shop Name is required.");
                return;
            }
            long billPaise = Money.parsePaise(billAmtField.getText());
            if (billPaise <= 0) {
                UiHelpers.showError(this, "Total Bill Amount must be greater than zero.");
                return;
            }
            long paidNowPaise = paidNowField.getText().isBlank() ? 0L : Money.parsePaise(paidNowField.getText());
            if (paidNowPaise < 0) {
                UiHelpers.showError(this, "Amount Paid cannot be negative.");
                return;
            }

            String dateIso = Dates.toIso(dateField.getText());
            Party shop = resolveSupplier(shopName);
            Job job = (Job) jobCombo.getSelectedItem();
            Long jobId = job == null ? null : job.getId();

            shopDao.addBill(dateIso, shop.getId(), billPaise, jobId, noteField.getText());
            if (paidNowPaise > 0) {
                PaidFrom pf = (PaidFrom) paidFromCombo.getSelectedItem();
                if (pf == null) pf = PaidFrom.CASH_IN_HAND;
                AccountType accType = pf == PaidFrom.BANK_SAVINGS ? AccountType.BANK : AccountType.CASH;
                Account acc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, accType);
                shopDao.addPayment(dateIso, shop.getId(), paidNowPaise, pf, acc.getId(), jobId, noteField.getText());
            }

            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not save shop bill: " + ex.getMessage());
        }
    }

    private void openPayShopDialog() {
        try {
            List<String> shopNames = summaries.stream().map(MaterialShopDao.ShopSummary::shopName).toList();
            JComboBox<String> shopCombo = UiHelpers.createAutocompleteCombo(shopNames);
            MaterialShopDao.ShopSummary selected = shopList.getSelectedValue();
            if (selected != null) {
                shopCombo.setSelectedItem(selected.shopName());
            }

            JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
            JTextField amtField = new JTextField(10);
            JComboBox<PaidFrom> paidFromCombo = new JComboBox<>(PaidFrom.values());
            JComboBox<Job> jobCombo = new JComboBox<>();
            jobCombo.addItem(null);
            for (Job j : jobDao.findAll()) jobCombo.addItem(j);
            JTextField noteField = new JTextField(18);

            JPanel p = new JPanel(new GridLayout(6, 2, 8, 8));
            p.add(new JLabel("Shop Name *:")); p.add(shopCombo);
            p.add(new JLabel("Date (DD/MM/YYYY):")); p.add(dateField);
            p.add(new JLabel("Amount Paid (₹) *:")); p.add(amtField);
            p.add(new JLabel("Paid From:")); p.add(paidFromCombo);
            p.add(new JLabel("Job (optional):")); p.add(jobCombo);
            p.add(new JLabel("Note:")); p.add(noteField);

            int res = JOptionPane.showConfirmDialog(this, p, "Record Payment to Raw Material Shop",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;

            String shopName = UiHelpers.getComboText(shopCombo);
            if (shopName.isBlank()) {
                UiHelpers.showError(this, "Shop Name is required.");
                return;
            }
            long paise = Money.parsePaise(amtField.getText());
            if (paise <= 0) {
                UiHelpers.showError(this, "Amount Paid must be greater than zero.");
                return;
            }
            String dateIso = Dates.toIso(dateField.getText());
            Party shop = resolveSupplier(shopName);
            Job job = (Job) jobCombo.getSelectedItem();
            Long jobId = job == null ? null : job.getId();

            PaidFrom pf = (PaidFrom) paidFromCombo.getSelectedItem();
            if (pf == null) pf = PaidFrom.CASH_IN_HAND;
            AccountType accType = pf == PaidFrom.BANK_SAVINGS ? AccountType.BANK : AccountType.CASH;
            Account acc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, accType);
            shopDao.addPayment(dateIso, shop.getId(), paise, pf, acc.getId(), jobId, noteField.getText());

            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not save payment: " + ex.getMessage());
        }
    }

    private Party resolveSupplier(String shopName) throws SQLException {
        Party shop = partyDao.findOrCreate(shopName, "Supplier");
        if (!"Supplier".equalsIgnoreCase(shop.getType())) {
            shop.setType("Supplier");
            partyDao.update(shop);
        }
        return shop;
    }

    private void deleteSelected() {
        int row = txTable.getSelectedRow();
        if (row < 0 || row >= currentTxs.size()) {
            UiHelpers.showInfo(this, "Select a row to delete.");
            return;
        }
        MaterialShopDao.ShopTx tx = currentTxs.get(row);
        if (!UiHelpers.confirmDelete(this, tx.txType() + " (" + Money.format(tx.amountPaise()) + ")")) {
            return;
        }
        try {
            shopDao.deleteTx(tx.id(), tx.entryId());
            refresh();
            onDataChanged.run();
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Delete failed: " + ex.getMessage());
        }
    }
}
