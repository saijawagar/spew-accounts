package com.spew.ui;

import com.spew.dao.AccountDao;
import com.spew.dao.CategoryDao;
import com.spew.dao.EntryDao;
import com.spew.dao.JobDao;
import com.spew.dao.MaterialShopDao;
import com.spew.dao.PartyDao;
import com.spew.dao.SmallWorkDao;
import com.spew.db.Database;
import com.spew.model.Workspace;
import com.spew.service.BackupService;
import com.spew.service.ReportService;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JToggleButton;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;

public class MainFrame extends JFrame {

    private Workspace currentWorkspace = Workspace.OFFICE;
    private final JTabbedPane tabs = new JTabbedPane();

    private final HomePanel homePanel;
    private final DayBookPanel dayBookPanel;
    private final CashTallyPanel cashTallyPanel;
    private final JobsPanel jobsPanel;
    private final SmallWorksPanel smallWorksPanel;
    private final MaterialShopPanel materialShopPanel;
    private final PartiesPanel partiesPanel;
    private final BillsPanel billsPanel;
    private final ReportsPanel reportsPanel;

    private final BackupService backupService;

    public MainFrame(Database db) {
        super("Sri Periyandavar Engineering Works — Accounts");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1240, 780);
        setLocationRelativeTo(null);

        AccountDao accountDao = new AccountDao(db);
        PartyDao partyDao = new PartyDao(db);
        CategoryDao categoryDao = new CategoryDao(db);
        JobDao jobDao = new JobDao(db);
        EntryDao entryDao = new EntryDao(db);
        SmallWorkDao smallWorkDao = new SmallWorkDao(db);
        MaterialShopDao materialShopDao = new MaterialShopDao(db);
        ReportService reportService = new ReportService(db);
        this.backupService = new BackupService(db);

        Runnable onDataChanged = this::refreshAll;

        homePanel = new HomePanel(accountDao, entryDao, partyDao, jobDao);
        dayBookPanel = new DayBookPanel(accountDao, entryDao, partyDao, categoryDao, jobDao, onDataChanged);
        cashTallyPanel = new CashTallyPanel(accountDao, onDataChanged);
        jobsPanel = new JobsPanel(accountDao, jobDao, partyDao, categoryDao, entryDao, onDataChanged);
        smallWorksPanel = new SmallWorksPanel(accountDao, smallWorkDao, onDataChanged);
        materialShopPanel = new MaterialShopPanel(accountDao, materialShopDao, partyDao, jobDao, onDataChanged);
        partiesPanel = new PartiesPanel(partyDao, entryDao);
        billsPanel = new BillsPanel(db, partyDao, jobDao);
        reportsPanel = new ReportsPanel(reportService, accountDao, partyDao, categoryDao, entryDao, onDataChanged);

        // Top bar with Office / Family workspace switch
        JPanel topBar = new JPanel(new BorderLayout(12, 8));
        topBar.setBorder(new EmptyBorder(10, 14, 6, 14));

        JLabel brandLabel = new JLabel("Sri Periyandavar Engineering Works");
        brandLabel.setFont(UiHelpers.FONT_TITLE);
        brandLabel.setForeground(UiHelpers.ACCENT_BLUE);
        topBar.add(brandLabel, BorderLayout.WEST);

        JPanel wsSwitchPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        JToggleButton officeBtn = new JToggleButton("OFFICE", true);
        JToggleButton familyBtn = new JToggleButton("FAMILY", false);
        ButtonGroup bg = new ButtonGroup();
        bg.add(officeBtn);
        bg.add(familyBtn);
        officeBtn.setFont(UiHelpers.FONT_BOLD);
        familyBtn.setFont(UiHelpers.FONT_BOLD);
        wsSwitchPanel.add(new JLabel("Workspace: "));
        wsSwitchPanel.add(officeBtn);
        wsSwitchPanel.add(familyBtn);
        for (var c : wsSwitchPanel.getComponents()) c.setFont(UiHelpers.FONT_BOLD);
        topBar.add(wsSwitchPanel, BorderLayout.CENTER);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton backupCopyBtn = new JButton("Copy Backup to Folder...");
        backupCopyBtn.setFont(UiHelpers.FONT_BASE);
        backupCopyBtn.setToolTipText("Database file: " + db.getDbPath().toAbsolutePath());
        rightActions.add(backupCopyBtn);
        topBar.add(rightActions, BorderLayout.EAST);

        add(topBar, BorderLayout.NORTH);

        tabs.setFont(UiHelpers.FONT_BOLD);
        rebuildTabs();
        add(tabs, BorderLayout.CENTER);

        officeBtn.addActionListener(e -> switchWorkspace(Workspace.OFFICE));
        familyBtn.addActionListener(e -> switchWorkspace(Workspace.FAMILY));

        backupCopyBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    Path dest = backupService.copyBackupToFolder(fc.getSelectedFile().toPath());
                    UiHelpers.showInfo(this, "Backup copied to:\n" + dest);
                } catch (Exception ex) {
                    UiHelpers.showError(this, "Backup failed: " + ex.getMessage());
                }
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                try {
                    backupService.createBackup();
                } catch (Exception ex) {
                    // Best-effort auto backup on close
                    System.err.println("Auto-backup warning: " + ex.getMessage());
                }
                dispose();
                System.exit(0);
            }
        });

        refreshAll();
    }

    private void switchWorkspace(Workspace ws) {
        this.currentWorkspace = ws;
        rebuildTabs();
        refreshAll();
    }

    private void rebuildTabs() {
        int prevIdx = tabs.getSelectedIndex();
        String prevTitle = prevIdx >= 0 ? tabs.getTitleAt(prevIdx) : "Home";

        tabs.removeAll();
        tabs.addTab("Home", homePanel);
        tabs.addTab("Day Book", dayBookPanel);
        tabs.addTab("Cash Tally", cashTallyPanel);
        if (currentWorkspace == Workspace.OFFICE) {
            tabs.addTab("Jobs", jobsPanel);
            tabs.addTab("Small Works", smallWorksPanel);
            tabs.addTab("Material Shops", materialShopPanel);
        }
        tabs.addTab("Parties", partiesPanel);
        if (currentWorkspace == Workspace.OFFICE) {
            tabs.addTab("Bills", billsPanel);
        }
        tabs.addTab("Reports", reportsPanel);

        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (tabs.getTitleAt(i).equals(prevTitle)) {
                tabs.setSelectedIndex(i);
                break;
            }
        }
    }

    public void refreshAll() {
        homePanel.refresh(currentWorkspace);
        dayBookPanel.refresh(currentWorkspace);
        cashTallyPanel.refresh(currentWorkspace);
        if (currentWorkspace == Workspace.OFFICE) {
            jobsPanel.refresh();
            smallWorksPanel.refresh();
            materialShopPanel.refresh();
        }
        partiesPanel.refresh();
        reportsPanel.refresh(currentWorkspace);
    }
}
