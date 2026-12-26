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
import com.spew.model.JobChange;
import com.spew.model.JobStatus;
import com.spew.model.JobSummary;
import com.spew.model.PaidFrom;
import com.spew.model.Party;
import com.spew.model.Workspace;
import com.spew.util.Dates;
import com.spew.util.Money;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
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
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * WhatsApp-style Jobs view:
 * - Left list shows only the job name (like a chat list)
 * - Right side shows that job's summary and all its spendings/payments as clean cards
 */
public class JobsPanel extends JPanel {

    private final AccountDao accountDao;
    private final JobDao jobDao;
    private final PartyDao partyDao;
    private final CategoryDao categoryDao;
    private final EntryDao entryDao;
    private final Runnable onDataChanged;

    private final CardLayout viewCards = new CardLayout();
    private final JPanel rootCards = new JPanel(viewCards);

    // Left: WhatsApp-style job list (just job names)
    private final DefaultListModel<JobSummary> jobListModel = new DefaultListModel<>();
    private final JList<JobSummary> jobList = new JList<>(jobListModel);

    // Right: Selected job "chat"
    private final JLabel chatTitleLabel = new JLabel("Select a job");
    private final JLabel chatStatsLabel = new JLabel(" ");
    private final JLabel warningLabel = new JLabel(" ");
    private final JPanel messagesPanel = new JPanel();
    private final JScrollPane messagesScroll;

    // Quick spend bar at the bottom of the chat
    private final JComboBox<String> quickCatCombo = UiHelpers.createAutocompleteCombo(
            List.of("Raw material", "Labour", "Machine rent", "Transportation", "Miscellaneous"));
    private final JComboBox<PaidFrom> quickPaidCombo = new JComboBox<>(PaidFrom.values());
    private final JTextField quickAmtField = new JTextField(8);
    private final JTextField quickReasonField = new JTextField(14);

    // Consolidated view (optional toggle)
    private final DefaultTableModel consolidatedModel;

    private List<JobSummary> summaries = new ArrayList<>();
    private JobSummary selectedSummary = null;

    private record ChatItem(String dateIso, String title, String subtitle, String amountText, boolean isIncoming) {}

    public JobsPanel(AccountDao accountDao, JobDao jobDao, PartyDao partyDao,
                     CategoryDao categoryDao, EntryDao entryDao, Runnable onDataChanged) {
        this.accountDao = accountDao;
        this.jobDao = jobDao;
        this.partyDao = partyDao;
        this.categoryDao = categoryDao;
        this.entryDao = entryDao;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(8, 8));
        setBorder(new EmptyBorder(10, 12, 10, 12));

        // Top bar
        JPanel topBar = new JPanel(new BorderLayout(8, 4));
        JPanel leftBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JButton newJobBtn = new JButton("+ New Job");
        JButton editJobBtn = new JButton("Edit Job");
        JButton addChangeBtn = new JButton("+/- Change");
        JButton addPaymentBtn = new JButton("+ Payment");
        JButton completeJobBtn = new JButton("Mark Done");
        UiHelpers.setLargeFont(newJobBtn, editJobBtn, addChangeBtn, addPaymentBtn, completeJobBtn);
        leftBtns.add(newJobBtn);
        leftBtns.add(editJobBtn);
        leftBtns.add(addChangeBtn);
        leftBtns.add(addPaymentBtn);
        leftBtns.add(completeJobBtn);

        JToggleButton consolidatedToggle = new JToggleButton("All Jobs Totals");
        consolidatedToggle.setFont(UiHelpers.FONT_BASE);
        topBar.add(leftBtns, BorderLayout.WEST);
        topBar.add(consolidatedToggle, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // Left sidebar: ONLY job names, clean WhatsApp-like rows
        jobList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        jobList.setFixedCellHeight(52);
        jobList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof JobSummary s) {
                    lbl.setText("  " + s.getJob().getTitle());
                    lbl.setFont(UiHelpers.FONT_BOLD);
                    lbl.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(230, 234, 240)));
                    if (!isSelected) {
                        lbl.setBackground(Color.WHITE);
                        lbl.setForeground(s.getJob().getStatus() == JobStatus.COMPLETED
                                ? new Color(110, 120, 130) : Color.BLACK);
                    }
                }
                return lbl;
            }
        });
        JScrollPane leftScroll = new JScrollPane(jobList);
        leftScroll.setPreferredSize(new Dimension(270, 500));

        // Right pane: WhatsApp-style chat area
        JPanel chatPane = new JPanel(new BorderLayout(8, 8));
        chatPane.setBackground(new Color(240, 243, 247));

        JPanel chatHeader = new JPanel(new GridLayout(3, 1, 2, 2));
        chatHeader.setBackground(Color.WHITE);
        chatHeader.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiHelpers.BORDER_GRAY),
                new EmptyBorder(10, 14, 10, 14)
        ));
        chatTitleLabel.setFont(UiHelpers.FONT_TITLE);
        chatStatsLabel.setFont(UiHelpers.FONT_BASE);
        warningLabel.setFont(UiHelpers.FONT_BOLD);
        warningLabel.setForeground(UiHelpers.ACCENT_RED);
        chatHeader.add(chatTitleLabel);
        chatHeader.add(chatStatsLabel);
        chatHeader.add(warningLabel);
        chatPane.add(chatHeader, BorderLayout.NORTH);

        messagesPanel.setLayout(new BoxLayout(messagesPanel, BoxLayout.Y_AXIS));
        messagesPanel.setBackground(new Color(240, 243, 247));
        messagesPanel.setBorder(new EmptyBorder(10, 14, 10, 14));
        messagesScroll = new JScrollPane(messagesPanel);
        messagesScroll.getVerticalScrollBar().setUnitIncrement(16);
        chatPane.add(messagesScroll, BorderLayout.CENTER);

        // Quick "+ Add Spend" bar at bottom of the job chat
        JPanel quickBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        quickBar.setBackground(Color.WHITE);
        quickBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiHelpers.BORDER_GRAY));
        UiHelpers.setLargeFont(quickPaidCombo, quickAmtField, quickReasonField);
        JButton quickAddBtn = new JButton("Add Spend");
        quickAddBtn.setFont(UiHelpers.FONT_BOLD);
        quickBar.add(new JLabel("Spend:"));
        quickBar.add(quickCatCombo);
        quickBar.add(quickPaidCombo);
        quickBar.add(new JLabel("₹"));
        quickBar.add(quickAmtField);
        quickBar.add(new JLabel("Note:"));
        quickBar.add(quickReasonField);
        quickBar.add(quickAddBtn);
        for (var c : quickBar.getComponents()) c.setFont(UiHelpers.FONT_BASE);
        quickAddBtn.setFont(UiHelpers.FONT_BOLD);
        chatPane.add(quickBar, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftScroll, chatPane);
        split.setDividerLocation(270);

        // Consolidated view
        consolidatedModel = new DefaultTableModel(
                new String[]{"Job", "Raw Mat.", "Labour", "Mach. Rent", "Transport", "Misc.", "Total Cost", "Cash/Bank", "Advance", "Own Pocket"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable consolidatedTable = new JTable(consolidatedModel);
        UiHelpers.styleTable(consolidatedTable);

        rootCards.add(split, "CHAT");
        rootCards.add(new JScrollPane(consolidatedTable), "CONSOLIDATED");
        add(rootCards, BorderLayout.CENTER);

        jobList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedJobChat();
            }
        });

        consolidatedToggle.addActionListener(e ->
                viewCards.show(rootCards, consolidatedToggle.isSelected() ? "CONSOLIDATED" : "CHAT"));

        newJobBtn.addActionListener(e -> openJobDialog(null));
        editJobBtn.addActionListener(e -> {
            if (selectedSummary == null) {
                UiHelpers.showInfo(this, "Select a job on the left first.");
                return;
            }
            openJobDialog(selectedSummary.getJob());
        });
        addChangeBtn.addActionListener(e -> openAddChangeDialog());
        addPaymentBtn.addActionListener(e -> openRecordPaymentDialog());
        completeJobBtn.addActionListener(e -> markSelectedCompleted());
        quickAddBtn.addActionListener(e -> addQuickSpend());
        quickAmtField.addActionListener(e -> addQuickSpend());
        quickReasonField.addActionListener(e -> addQuickSpend());
    }

    public void refresh() {
        try {
            Long prevJobId = selectedSummary != null ? selectedSummary.getJob().getId() : null;
            summaries = jobDao.getAllJobSummaries();

            jobListModel.clear();
            consolidatedModel.setRowCount(0);

            long sumRaw = 0, sumLab = 0, sumMach = 0, sumTrans = 0, sumMisc = 0, sumCost = 0;
            long sumCashBank = 0, sumAdv = 0, sumPocket = 0;

            int selectIdx = -1;
            for (int i = 0; i < summaries.size(); i++) {
                JobSummary s = summaries.get(i);
                jobListModel.addElement(s);
                if (prevJobId != null && s.getJob().getId() == prevJobId) {
                    selectIdx = i;
                }

                long raw = s.getCostsByKind().getOrDefault(CostKind.RAW_MATERIAL, 0L);
                long lab = s.getCostsByKind().getOrDefault(CostKind.LABOUR, 0L);
                long mach = s.getCostsByKind().getOrDefault(CostKind.MACHINE_RENT, 0L);
                long trans = s.getCostsByKind().getOrDefault(CostKind.TRANSPORTATION, 0L);
                long misc = s.getCostsByKind().getOrDefault(CostKind.MISCELLANEOUS, 0L);
                long cb = s.getCostsBySource().getOrDefault(PaidFrom.CASH_IN_HAND, 0L)
                        + s.getCostsBySource().getOrDefault(PaidFrom.BANK_SAVINGS, 0L);
                long adv = s.getCostsBySource().getOrDefault(PaidFrom.JOB_ADVANCE, 0L);
                long pkt = s.getCostsBySource().getOrDefault(PaidFrom.OWN_POCKET, 0L);

                sumRaw += raw; sumLab += lab; sumMach += mach; sumTrans += trans; sumMisc += misc;
                sumCost += s.getJobCostsPaise();
                sumCashBank += cb; sumAdv += adv; sumPocket += pkt;

                consolidatedModel.addRow(new Object[]{
                        s.getJob().getTitle(),
                        Money.format(raw), Money.format(lab), Money.format(mach),
                        Money.format(trans), Money.format(misc), Money.format(s.getJobCostsPaise()),
                        Money.format(cb), Money.format(adv), Money.format(pkt)
                });
            }

            consolidatedModel.addRow(new Object[]{
                    "TOTAL",
                    Money.format(sumRaw), Money.format(sumLab), Money.format(sumMach),
                    Money.format(sumTrans), Money.format(sumMisc), Money.format(sumCost),
                    Money.format(sumCashBank), Money.format(sumAdv), Money.format(sumPocket)
            });

            if (!summaries.isEmpty()) {
                jobList.setSelectedIndex(selectIdx >= 0 ? selectIdx : 0);
            } else {
                loadSelectedJobChat();
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading jobs: " + ex.getMessage());
        }
    }

    private void loadSelectedJobChat() {
        selectedSummary = jobList.getSelectedValue();
        messagesPanel.removeAll();

        if (selectedSummary == null) {
            chatTitleLabel.setText("Select a job on the left");
            chatStatsLabel.setText(" ");
            warningLabel.setText(" ");
            messagesPanel.revalidate();
            messagesPanel.repaint();
            return;
        }

        Job j = selectedSummary.getJob();
        chatTitleLabel.setText(j.getTitle() + "  (" + j.getPartyName() + " • " + j.getStatus().getLabel() + ")");
        chatStatsLabel.setText("Final: " + Money.format(selectedSummary.getFinalAmountPaise())
                + "   |   Received: " + Money.format(selectedSummary.getPaymentsReceivedPaise())
                + "   |   Balance: " + Money.format(selectedSummary.getBalanceToCollectPaise())
                + "   |   Costs: " + Money.format(selectedSummary.getJobCostsPaise())
                + "   |   Profit: " + Money.format(selectedSummary.getJobProfitPaise()));

        if (selectedSummary.isCostWarning80Percent()) {
            warningLabel.setText("Warning: Job costs reached 80%+ of final amount!");
        } else {
            warningLabel.setText("Estimate vs Actual — Days: " + j.getEstimatedDays()
                    + " vs " + selectedSummary.getActualLabourDays()
                    + " | Labour: " + Money.format(j.getEstimatedLabourCostPaise())
                    + " vs " + Money.format(selectedSummary.getActualLabourCostPaise())
                    + " | Material: " + Money.format(j.getEstimatedMaterialCostPaise())
                    + " vs " + Money.format(selectedSummary.getActualRawMaterialPaise()));
            warningLabel.setForeground(new Color(90, 100, 115));
        }

        try {
            List<ChatItem> feed = new ArrayList<>();
            for (JobChange jc : jobDao.getJobChanges(j.getId())) {
                feed.add(new ChatItem(
                        jc.getDate(),
                        "Design Change",
                        jc.getNote(),
                        (jc.getAmountDeltaPaise() >= 0 ? "+" : "") + Money.format(jc.getAmountDeltaPaise()),
                        true
                ));
            }
            for (Entry e : entryDao.findByJob(j.getId())) {
                String sub = e.getPaidFrom().getLabel();
                if (e.getWorkersCount() != null) sub += " • " + e.getWorkersCount() + " workers";
                if (e.isFaultyOrReplaced()) sub += " • FAULTY/REPLACED";
                if (e.getReason() != null && !e.getReason().isBlank()) sub += " — " + e.getReason();
                feed.add(new ChatItem(
                        e.getDate(),
                        e.getCategoryName(),
                        sub,
                        Money.format(e.getAmountPaise()),
                        e.getDirection() == Direction.IN
                ));
            }
            feed.sort(Comparator.comparing(ChatItem::dateIso).reversed());

            if (feed.isEmpty()) {
                JLabel empty = new JLabel("No spendings or payments yet for this job.");
                empty.setFont(UiHelpers.FONT_BASE);
                empty.setForeground(Color.GRAY);
                messagesPanel.add(empty);
            } else {
                for (ChatItem item : feed) {
                    messagesPanel.add(createMessageCard(item));
                    messagesPanel.add(Box.createVerticalStrut(8));
                }
            }
        } catch (SQLException ex) {
            UiHelpers.showError(this, "Error loading job spendings: " + ex.getMessage());
        }

        messagesPanel.revalidate();
        messagesPanel.repaint();
    }

    private JPanel createMessageCard(ChatItem item) {
        JPanel row = new JPanel(new FlowLayout(item.isIncoming() ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));

        JPanel bubble = new JPanel(new BorderLayout(10, 4));
        bubble.setPreferredSize(new Dimension(540, 66));
        bubble.setBackground(item.isIncoming() ? new Color(225, 247, 232) : Color.WHITE);
        bubble.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(item.isIncoming() ? new Color(170, 220, 185) : UiHelpers.BORDER_GRAY, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));

        JLabel titleLbl = new JLabel(item.title() + "   •   " + Dates.toDisplay(item.dateIso()));
        titleLbl.setFont(UiHelpers.FONT_BOLD);

        JLabel amtLbl = new JLabel(item.amountText());
        amtLbl.setFont(UiHelpers.FONT_BOLD);
        amtLbl.setForeground(item.isIncoming() ? UiHelpers.ACCENT_GREEN : UiHelpers.ACCENT_RED);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(titleLbl, BorderLayout.WEST);
        top.add(amtLbl, BorderLayout.EAST);

        JLabel subLbl = new JLabel(item.subtitle());
        subLbl.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 13));
        subLbl.setForeground(new Color(85, 95, 110));

        bubble.add(top, BorderLayout.NORTH);
        bubble.add(subLbl, BorderLayout.CENTER);
        row.add(bubble);
        return row;
    }

    private void addQuickSpend() {
        if (selectedSummary == null) {
            UiHelpers.showInfo(this, "Select a job on the left first.");
            return;
        }
        String catText = UiHelpers.getComboText(quickCatCombo);
        if (catText.isBlank()) {
            UiHelpers.showError(this, "Pick or type what the spend is for.");
            return;
        }
        try {
            long paise = Money.parsePaise(quickAmtField.getText());
            if (paise <= 0) {
                UiHelpers.showError(this, "Enter an amount greater than zero.");
                return;
            }
            PaidFrom pf = (PaidFrom) quickPaidCombo.getSelectedItem();
            if (pf == null) pf = PaidFrom.CASH_IN_HAND;
            AccountType accType = pf == PaidFrom.BANK_SAVINGS ? AccountType.BANK : AccountType.CASH;
            Account acc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, accType);
            Category cat = categoryDao.findOrCreate(catText, Workspace.OFFICE);

            Entry e = new Entry();
            e.setDate(Dates.todayIso());
            e.setWorkspace(Workspace.OFFICE);
            e.setPartyId(selectedSummary.getJob().getPartyId());
            e.setCategoryId(cat.getId());
            e.setCategoryName(cat.getName());
            e.setCostKind(cat.getCostKind() != null ? cat.getCostKind() : CostKind.MISCELLANEOUS);
            e.setJobId(selectedSummary.getJob().getId());
            e.setAccountId(acc.getId());
            e.setPaidFrom(pf);
            e.setDirection(Direction.OUT);
            e.setAmountPaise(paise);
            e.setReason(quickReasonField.getText());
            entryDao.insert(e);

            quickAmtField.setText("");
            quickReasonField.setText("");
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not add spend: " + ex.getMessage());
        }
    }

    private void openJobDialog(Job existing) {
        try {
            List<String> partyNames = partyDao.findAll().stream().map(Party::getName).toList();
            JComboBox<String> partyCombo = UiHelpers.createAutocompleteCombo(partyNames);
            JTextField titleField = new JTextField(18);
            JTextField sizeField = new JTextField(12);
            JTextField quotedField = new JTextField("0", 10);
            JTextField estDaysField = new JTextField("0", 6);
            JTextField estLabourField = new JTextField("0", 10);
            JTextField estMatField = new JTextField("0", 10);
            JComboBox<JobStatus> statusCombo = new JComboBox<>(JobStatus.values());
            JTextField startDateField = new JTextField(Dates.todayDisplay(), 10);

            if (existing != null) {
                partyCombo.setSelectedItem(existing.getPartyName());
                titleField.setText(existing.getTitle());
                sizeField.setText(existing.getSize());
                quotedField.setText(Money.formatPlain(existing.getQuotedAmountPaise()));
                estDaysField.setText(String.valueOf(existing.getEstimatedDays()));
                estLabourField.setText(Money.formatPlain(existing.getEstimatedLabourCostPaise()));
                estMatField.setText(Money.formatPlain(existing.getEstimatedMaterialCostPaise()));
                statusCombo.setSelectedItem(existing.getStatus());
                if (existing.getStartDate() != null) {
                    startDateField.setText(Dates.toDisplay(existing.getStartDate()));
                }
            }

            JPanel p = new JPanel(new GridLayout(9, 2, 8, 6));
            p.add(new JLabel("Customer Name *:")); p.add(partyCombo);
            p.add(new JLabel("Job Title *:")); p.add(titleField);
            p.add(new JLabel("Size / Dimensions:")); p.add(sizeField);
            p.add(new JLabel("Quoted Amount (₹) *:")); p.add(quotedField);
            p.add(new JLabel("Estimated Days:")); p.add(estDaysField);
            p.add(new JLabel("Total Labour Cost (₹):")); p.add(estLabourField);
            p.add(new JLabel("Total Material Cost (₹):")); p.add(estMatField);
            p.add(new JLabel("Status:")); p.add(statusCombo);
            p.add(new JLabel("Start Date (DD/MM/YYYY):")); p.add(startDateField);

            int res = JOptionPane.showConfirmDialog(this, p, existing == null ? "New Job / Quotation" : "Edit Job",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;

            String custName = UiHelpers.getComboText(partyCombo);
            String title = titleField.getText().trim();
            if (custName.isBlank() || title.isBlank()) {
                UiHelpers.showError(this, "Customer name and Job title are required.");
                return;
            }

            Party party = partyDao.findOrCreate(custName, "Customer");
            Job j = existing != null ? existing : new Job();
            j.setPartyId(party.getId());
            j.setTitle(title);
            j.setSize(sizeField.getText().trim());
            j.setQuotedAmountPaise(Money.parsePaise(quotedField.getText()));
            j.setEstimatedDays(Integer.parseInt(estDaysField.getText().trim()));
            j.setEstimatedLabourCostPaise(Money.parsePaise(estLabourField.getText()));
            j.setEstimatedMaterialCostPaise(Money.parsePaise(estMatField.getText()));
            j.setStatus((JobStatus) statusCombo.getSelectedItem());
            j.setStartDate(Dates.toIso(startDateField.getText()));
            if (j.getStatus() == JobStatus.COMPLETED && (j.getCompletedDate() == null || j.getCompletedDate().isBlank())) {
                j.setCompletedDate(Dates.todayIso());
            }

            if (existing == null) jobDao.insert(j);
            else jobDao.update(j);
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not save job: " + ex.getMessage());
        }
    }

    private void openAddChangeDialog() {
        if (selectedSummary == null) {
            UiHelpers.showInfo(this, "Select a job on the left first.");
            return;
        }
        JTextField deltaField = new JTextField(10);
        JTextField noteField = new JTextField(18);
        JPanel p = new JPanel(new GridLayout(2, 2, 8, 8));
        p.add(new JLabel("Increase (+) or Reduction (-) in ₹:")); p.add(deltaField);
        p.add(new JLabel("Short Note:")); p.add(noteField);

        int res = JOptionPane.showConfirmDialog(this, p, "Add Design Change",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;

        try {
            JobChange jc = new JobChange();
            jc.setJobId(selectedSummary.getJob().getId());
            jc.setDate(Dates.todayIso());
            jc.setAmountDeltaPaise(Money.parsePaise(deltaField.getText()));
            jc.setNote(noteField.getText());
            jobDao.addJobChange(jc);
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Invalid change amount: " + ex.getMessage());
        }
    }

    private void openRecordPaymentDialog() {
        if (selectedSummary == null) {
            UiHelpers.showInfo(this, "Select a job on the left first.");
            return;
        }
        JTextField dateField = new JTextField(Dates.todayDisplay(), 10);
        JTextField amtField = new JTextField(10);
        JComboBox<AccountType> accCombo = new JComboBox<>(AccountType.values());
        JTextField noteField = new JTextField(18);

        JPanel p = new JPanel(new GridLayout(4, 2, 8, 8));
        p.add(new JLabel("Date (DD/MM/YYYY):")); p.add(dateField);
        p.add(new JLabel("Amount Received (₹):")); p.add(amtField);
        p.add(new JLabel("Received Into:")); p.add(accCombo);
        p.add(new JLabel("Note:")); p.add(noteField);

        int res = JOptionPane.showConfirmDialog(this, p, "Record Payment",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;

        try {
            long paise = Money.parsePaise(amtField.getText());
            if (paise <= 0) throw new IllegalArgumentException("Amount must be positive");
            AccountType type = (AccountType) accCombo.getSelectedItem();
            Account acc = accountDao.findByWorkspaceAndType(Workspace.OFFICE, type);
            Category cat = categoryDao.findOrCreate("Customer payment", Workspace.OFFICE);

            Entry e = new Entry();
            e.setDate(Dates.toIso(dateField.getText()));
            e.setWorkspace(Workspace.OFFICE);
            e.setPartyId(selectedSummary.getJob().getPartyId());
            e.setCategoryId(cat.getId());
            e.setCategoryName(cat.getName());
            e.setJobId(selectedSummary.getJob().getId());
            e.setAccountId(acc.getId());
            e.setPaidFrom(type == AccountType.BANK ? PaidFrom.BANK_SAVINGS : PaidFrom.CASH_IN_HAND);
            e.setDirection(Direction.IN);
            e.setAmountPaise(paise);
            e.setReason(noteField.getText());
            entryDao.insert(e);

            Job j = selectedSummary.getJob();
            if (j.getStatus() == JobStatus.QUOTED) {
                j.setStatus(JobStatus.IN_PROGRESS);
                if (j.getStartDate() == null || j.getStartDate().isBlank()) j.setStartDate(e.getDate());
                jobDao.update(j);
            }
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not record payment: " + ex.getMessage());
        }
    }

    private void markSelectedCompleted() {
        if (selectedSummary == null) {
            UiHelpers.showInfo(this, "Select a job on the left first.");
            return;
        }
        String compDate = JOptionPane.showInputDialog(this, "Completion Date (DD/MM/YYYY):", Dates.todayDisplay());
        if (compDate == null) return;
        try {
            Job j = selectedSummary.getJob();
            j.setStatus(JobStatus.COMPLETED);
            j.setCompletedDate(Dates.toIso(compDate));
            jobDao.update(j);
            refresh();
            onDataChanged.run();
        } catch (Exception ex) {
            UiHelpers.showError(this, "Could not mark completed: " + ex.getMessage());
        }
    }
}
