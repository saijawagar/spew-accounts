package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.CategoryDao;
import com.spew.dao.EntryDao;
import com.spew.dao.PartyDao;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.Category;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.PaidFrom;
import com.spew.model.Party;
import com.spew.model.Workspace;
import com.spew.service.ExcelImportService;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;

/**
 * Shows every row from the Excel file for review before saving.
 * Original Excel files are never modified.
 */
public class ExcelImportDialog extends JDialog {

    private boolean imported = false;

    public ExcelImportDialog(JFrame owner, List<ExcelImportService.ImportRow> rows,
                             AccountDao accountDao, PartyDao partyDao,
                             CategoryDao categoryDao, EntryDao entryDao) {
        super(owner, "Review Excel Import (" + rows.size() + " rows)", true);
        setSize(980, 560);
        setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        JLabel info = new JLabel("Review every row before saving. Dates marked 'Check day/month' can be edited directly below.");
        info.setFont(UiHelpers.FONT_BOLD);
        root.add(info, BorderLayout.NORTH);

        String[] cols = {"Import?", "Date (DD/MM/YYYY)", "Workspace", "Party", "Category", "In/Out", "Account", "Amount (₹)", "Reason / Note"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override public Class<?> getColumnClass(int col) {
                return col == 0 ? Boolean.class : String.class;
            }
        };

        for (ExcelImportService.ImportRow r : rows) {
            String note = r.reason;
            if (r.dateUncertain && !r.note.isBlank()) {
                note = "[" + r.note + "] " + note;
            }
            model.addRow(new Object[]{
                    r.include,
                    r.dateDisplay,
                    r.workspace.name(),
                    r.partyName,
                    r.categoryName,
                    r.direction.name(),
                    r.accountType,
                    Money.formatPlain(r.amountPaise),
                    note.trim()
            });
        }

        JTable table = new JTable(model);
        UiHelpers.styleTable(table);
        root.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        JButton cancelBtn = new JButton("Cancel");
        JButton saveBtn = new JButton("Save Checked Rows");
        UiHelpers.setLargeFont(cancelBtn, saveBtn);
        btns.add(cancelBtn);
        btns.add(saveBtn);
        root.add(btns, BorderLayout.SOUTH);

        cancelBtn.addActionListener(e -> dispose());
        saveBtn.addActionListener(e -> {
            if (table.isEditing()) {
                table.getCellEditor().stopCellEditing();
            }
            try {
                int savedCount = 0;
                for (int i = 0; i < model.getRowCount(); i++) {
                    Boolean inc = (Boolean) model.getValueAt(i, 0);
                    if (inc == null || !inc) continue;

                    String dateIso = Dates.toIso(model.getValueAt(i, 1).toString());
                    Workspace ws = Workspace.valueOf(model.getValueAt(i, 2).toString().trim().toUpperCase());
                    String partyName = model.getValueAt(i, 3).toString().trim();
                    String catName = model.getValueAt(i, 4).toString().trim();
                    Direction dir = Direction.valueOf(model.getValueAt(i, 5).toString().trim().toUpperCase());
                    AccountType accType = "BANK".equalsIgnoreCase(model.getValueAt(i, 6).toString().trim())
                            ? AccountType.BANK : AccountType.CASH;
                    long amountPaise = Money.parsePaise(model.getValueAt(i, 7).toString());
                    if (amountPaise <= 0) continue;
                    String reason = model.getValueAt(i, 8).toString().trim();

                    Party party = partyName.isBlank() ? null : partyDao.findOrCreate(partyName, "Customer");
                    Category cat = categoryDao.findOrCreate(catName.isBlank() ? "Miscellaneous" : catName, ws);
                    Account acc = accountDao.findByWorkspaceAndType(ws, accType);

                    Entry entry = new Entry();
                    entry.setDate(dateIso);
                    entry.setWorkspace(ws);
                    entry.setPartyId(party == null ? null : party.getId());
                    entry.setCategoryId(cat.getId());
                    entry.setCategoryName(cat.getName());
                    entry.setCostKind(cat.getCostKind());
                    entry.setAccountId(acc.getId());
                    entry.setPaidFrom(accType == AccountType.BANK ? PaidFrom.BANK_SAVINGS : PaidFrom.CASH_IN_HAND);
                    entry.setDirection(dir);
                    entry.setAmountPaise(amountPaise);
                    entry.setReason(reason);
                    entry.setGeneralExpense(ws == Workspace.OFFICE && dir == Direction.OUT && cat.isGeneralExpense());
                    entryDao.insert(entry);
                    savedCount++;
                }
                imported = true;
                UiHelpers.showInfo(this, "Imported " + savedCount + " rows successfully.");
                dispose();
            } catch (Exception ex) {
                UiHelpers.showError(this, "Import error: " + ex.getMessage());
            }
        });

        setContentPane(root);
    }

    public boolean isImported() {
        return imported;
    }
}
