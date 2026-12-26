package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.db.Database;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.Workspace;
import com.spew.util.Money;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.sql.SQLException;

/**
 * Shown only on the very first start to ask for opening Cash and Bank balances.
 */
public class OpeningBalanceDialog extends JDialog {

    private final JTextField officeCashField = new JTextField("0");
    private final JTextField officeBankField = new JTextField("0");
    private final JTextField familyCashField = new JTextField("0");
    private final JTextField familyBankField = new JTextField("0");

    public OpeningBalanceDialog(JFrame owner, Database db, AccountDao accountDao) {
        super(owner, "Opening Balances (First Start)", true);
        setLayout(new BorderLayout(12, 12));
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(18, 20, 18, 20));

        JLabel header = new JLabel("Enter today's starting Cash and Bank balances (in ₹):");
        header.setFont(UiHelpers.FONT_TITLE);
        root.add(header, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(4, 2, 10, 10));
        UiHelpers.setLargeFont(officeCashField, officeBankField, familyCashField, familyBankField);

        form.add(new JLabel("Office Cash in hand (₹):"));
        form.add(officeCashField);
        form.add(new JLabel("Office Bank savings (₹):"));
        form.add(officeBankField);
        form.add(new JLabel("Family Cash in hand (₹):"));
        form.add(familyCashField);
        form.add(new JLabel("Family Bank savings (₹):"));
        form.add(familyBankField);
        for (var c : form.getComponents()) {
            c.setFont(UiHelpers.FONT_BASE);
        }
        root.add(form, BorderLayout.CENTER);

        JButton saveBtn = new JButton("Save & Start");
        saveBtn.setFont(UiHelpers.FONT_BOLD);
        saveBtn.addActionListener(e -> {
            try {
                long oc = Money.parsePaise(officeCashField.getText());
                long ob = Money.parsePaise(officeBankField.getText());
                long fc = Money.parsePaise(familyCashField.getText());
                long fb = Money.parsePaise(familyBankField.getText());

                Account aOc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, AccountType.CASH);
                Account aOb = accountDao.findByWorkspaceAndType(Workspace.OFFICE, AccountType.BANK);
                Account aFc = accountDao.findByWorkspaceAndType(Workspace.FAMILY, AccountType.CASH);
                Account aFb = accountDao.findByWorkspaceAndType(Workspace.FAMILY, AccountType.BANK);

                accountDao.setOpeningBalance(aOc.getId(), oc);
                accountDao.setOpeningBalance(aOb.getId(), ob);
                accountDao.setOpeningBalance(aFc.getId(), fc);
                accountDao.setOpeningBalance(aFb.getId(), fb);
                db.markInitialized();
                dispose();
            } catch (IllegalArgumentException ex) {
                UiHelpers.showError(this, "Please enter valid rupee amounts.");
            } catch (SQLException ex) {
                UiHelpers.showError(this, "Database error: " + ex.getMessage());
            }
        });

        JPanel btnPanel = new JPanel();
        btnPanel.add(saveBtn);
        root.add(btnPanel, BorderLayout.SOUTH);

        setContentPane(root);
        pack();
        setLocationRelativeTo(owner);
    }
}
