package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.EntryDao;
import com.spew.dao.JobDao;
import com.spew.dao.PartyDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.JobSummary;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.util.List;

public class HomePanel extends JPanel {

    private final AccountDao accountDao;
    private final EntryDao entryDao;
    private final PartyDao partyDao;
    private final JobDao jobDao;

    private final JLabel cashLabel = new JLabel("₹0.00");
    private final JLabel bankLabel = new JLabel("₹0.00");
    private final JLabel todayInLabel = new JLabel("₹0.00");
    private final JLabel todayOutLabel = new JLabel("₹0.00");
    private final JLabel ownPocketLabel = new JLabel("₹0.00");

    private final DefaultTableModel receivablesModel;
    private final DefaultTableModel warningsModel;
    private final JPanel bottomSplit;

    public HomePanel(AccountDao accountDao, EntryDao entryDao, PartyDao partyDao, JobDao jobDao) {
        this.accountDao = accountDao;
        this.entryDao = entryDao;
        this.partyDao = partyDao;
        this.jobDao = jobDao;

        setLayout(new BorderLayout(14, 14));
        setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel kpiRow = new JPanel(new GridLayout(1, 5, 12, 12));
        kpiRow.add(UiHelpers.createKpiCard("Cash in Hand", cashLabel, UiHelpers.ACCENT_BLUE));
        kpiRow.add(UiHelpers.createKpiCard("Bank Savings", bankLabel, UiHelpers.ACCENT_BLUE));
        kpiRow.add(UiHelpers.createKpiCard("Today's Money In", todayInLabel, UiHelpers.ACCENT_GREEN));
        kpiRow.add(UiHelpers.createKpiCard("Today's Money Out", todayOutLabel, UiHelpers.ACCENT_RED));
        kpiRow.add(UiHelpers.createKpiCard("Own Pocket Total", ownPocketLabel, UiHelpers.ACCENT_AMBER));
        add(kpiRow, BorderLayout.NORTH);

        receivablesModel = new DefaultTableModel(new String[]{"Customer", "Job", "Amount Owed", "Since"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable receivablesTable = new JTable(receivablesModel);
        UiHelpers.styleTable(receivablesTable);

        JPanel recPanel = new JPanel(new BorderLayout(6, 6));
        recPanel.setBorder(BorderFactory.createTitledBorder("Money to Collect (Customers who still owe)"));
        recPanel.add(new JScrollPane(receivablesTable), BorderLayout.CENTER);

        warningsModel = new DefaultTableModel(new String[]{"Job", "Customer", "Final Amount", "Costs So Far", "Used %"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable warningsTable = new JTable(warningsModel);
        UiHelpers.styleTable(warningsTable);

        JPanel warnPanel = new JPanel(new BorderLayout(6, 6));
        warnPanel.setBorder(BorderFactory.createTitledBorder("Profit Warnings (Costs >= 80% of Job Amount)"));
        warnPanel.add(new JScrollPane(warningsTable), BorderLayout.CENTER);

        bottomSplit = new JPanel(new GridLayout(1, 2, 12, 12));
        bottomSplit.add(recPanel);
        bottomSplit.add(warnPanel);
        add(bottomSplit, BorderLayout.CENTER);
    }

    public void refresh(Workspace ws) {
        try {
            Account cash = accountDao.findByWorkspaceAndType(ws, AccountType.CASH);
            Account bank = accountDao.findByWorkspaceAndType(ws, AccountType.BANK);
            cashLabel.setText(Money.format(accountDao.getCalculatedBalance(cash.getId())));
            bankLabel.setText(Money.format(accountDao.getCalculatedBalance(bank.getId())));

            EntryDao.TodayTotals tt = entryDao.getDayTotals(ws, Dates.todayIso());
            todayInLabel.setText(Money.format(tt.inPaise()));
            todayOutLabel.setText(Money.format(tt.outPaise()));
            ownPocketLabel.setText(Money.format(entryDao.getOwnPocketTotal(ws)));

            receivablesModel.setRowCount(0);
            warningsModel.setRowCount(0);
            bottomSplit.setVisible(ws == Workspace.OFFICE);

            if (ws == Workspace.OFFICE) {
                for (PartyDao.ReceivableItem r : partyDao.getMoneyToCollect()) {
                    receivablesModel.addRow(new Object[]{
                            r.partyName(),
                            r.jobTitle(),
                            Money.format(r.balancePaise()),
                            r.sinceDateIso().isBlank() ? "-" : Dates.toDisplay(r.sinceDateIso())
                    });
                }
                List<JobSummary> summaries = jobDao.getAllJobSummaries();
                for (JobSummary js : summaries) {
                    if (js.isCostWarning80Percent() && js.getJob().getStatus() != com.spew.model.JobStatus.COMPLETED) {
                        long finalAmt = js.getFinalAmountPaise();
                        long pct = finalAmt > 0 ? (js.getJobCostsPaise() * 100L) / finalAmt : 0;
                        warningsModel.addRow(new Object[]{
                                js.getJob().getTitle(),
                                js.getJob().getPartyName(),
                                Money.format(finalAmt),
                                Money.format(js.getJobCostsPaise()),
                                pct + "%"
                        });
                    }
                }
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Failed to load Home summary: " + ex.getMessage());
        }
    }
}
