package com.spew;

import com.formdev.flatlaf.FlatLightLaf;
import com.spew.dao.AccountDao;
import com.spew.db.Database;
import com.spew.ui.MainFrame;
import com.spew.ui.OpeningBalanceDialog;
import com.spew.ui.UiHelpers;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;
import java.nio.file.Paths;

public class App {

    public static void main(String[] args) {
        Path customDir = null;
        for (String arg : args) {
            if (arg.startsWith("--data-dir=")) {
                customDir = Paths.get(arg.substring("--data-dir=".length()));
            }
        }

        final Database db = customDir != null ? new Database(customDir) : new Database();
        try {
            db.initialize();
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }

        SwingUtilities.invokeLater(() -> {
            FlatLightLaf.setup();
            UIManager.put("defaultFont", UiHelpers.FONT_BASE);

            MainFrame frame = new MainFrame(db);
            try {
                if (db.isFirstStart()) {
                    OpeningBalanceDialog dlg = new OpeningBalanceDialog(frame, db, new AccountDao(db));
                    dlg.setVisible(true);
                    frame.refreshAll();
                }
            } catch (Exception ex) {
                UiHelpers.showError(frame, "Startup warning: " + ex.getMessage());
            }
            frame.setVisible(true);
        });
    }
}
