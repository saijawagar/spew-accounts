package com.spew.ui;

import com.spew.dao.EntryDao;
import com.spew.dao.PartyDao;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.Party;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.sql.SQLException;
import java.util.List;

/**
 * Shows one person's full account (advances, returns, payments, and net balance).
 */
public class PartiesPanel extends JPanel {

    private final PartyDao partyDao;
    private final EntryDao entryDao;

    private final JComboBox<Party> partyCombo = new JComboBox<>();
    private final JLabel summaryLabel = new JLabel("Total In: ₹0.00 | Total Out: ₹0.00 | Net: ₹0.00");
    private final DefaultTableModel model;

    public PartiesPanel(PartyDao partyDao, EntryDao entryDao) {
        this.partyDao = partyDao;
        this.entryDao = entryDao;

        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 6));
        partyCombo.setFont(UiHelpers.FONT_BASE);
        summaryLabel.setFont(UiHelpers.FONT_BOLD);
        top.add(new JLabel("Select Person / Party:"));
        top.add(partyCombo);
        top.add(summaryLabel);
        for (var c : top.getComponents()) c.setFont(UiHelpers.FONT_BASE);
        summaryLabel.setFont(UiHelpers.FONT_BOLD);
        add(top, BorderLayout.NORTH);

        model = new DefaultTableModel(
                new String[]{"Date", "Workspace", "Category", "Job", "In / Out", "Paid From", "Amount", "Reason"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(model);
        UiHelpers.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        partyCombo.addActionListener(e -> loadSelectedParty());
    }

    public void refresh() {
        try {
            Party prev = (Party) partyCombo.getSelectedItem();
            List<Party> parties = partyDao.findAll();
            partyCombo.removeAllItems();
            for (Party p : parties) {
                partyCombo.addItem(p);
            }
            if (prev != null) {
                for (int i = 0; i < partyCombo.getItemCount(); i++) {
                    if (partyCombo.getItemAt(i).getId() == prev.getId()) {
                        partyCombo.setSelectedIndex(i);
                        break;
                    }
                }
            }
            loadSelectedParty();
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading parties: " + ex.getMessage());
        }
    }

    private void loadSelectedParty() {
        model.setRowCount(0);
        Party p = (Party) partyCombo.getSelectedItem();
        if (p == null) {
            summaryLabel.setText("No party selected");
            return;
        }
        try {
            List<Entry> entries = entryDao.findByParty(p.getId());
            long totalIn = 0;
            long totalOut = 0;
            for (Entry e : entries) {
                if (e.getDirection() == Direction.IN) totalIn += e.getAmountPaise();
                else totalOut += e.getAmountPaise();
                model.addRow(new Object[]{
                        Dates.toDisplay(e.getDate()),
                        e.getWorkspace().getLabel(),
                        e.getCategoryName(),
                        e.getJobTitle(),
                        e.getDirection().getLabel(),
                        e.getPaidFrom().getLabel(),
                        Money.format(e.getAmountPaise()),
                        e.getReason()
                });
            }
            summaryLabel.setText("Total In: " + Money.format(totalIn)
                    + "   |   Total Out: " + Money.format(totalOut)
                    + "   |   Net (In - Out): " + Money.format(totalIn - totalOut));
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading ledger: " + ex.getMessage());
        }
    }
}
