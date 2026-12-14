package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Report;
import com.denguewatch.model.User;
import com.denguewatch.model.Zone;
import com.denguewatch.service.AuthService;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.ReportService;
import com.denguewatch.service.TaskService;
import com.denguewatch.util.AppClock;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * City Corporation Officer dashboard: verify/reject pending reports, manually set Area or
 * whole Zone colors anytime, send custom notices to zones, assign cleaners, approve or send back
 * completed cleaning tasks, and advance demo clock.
 */
public class OfficerPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final AuthService authService;
    private final BlockService blockService;
    private final ReportService reportService;
    private final TaskService taskService;
    private final AppClock clock;
    private final MainFrame mainFrame;

    private Officer currentOfficer;

    private final JTextArea summaryArea = new JTextArea();
    private final JTextArea statusFeedbackArea = new JTextArea(" ");

    private final DefaultTableModel pendingReportsModel;
    private final JTable pendingReportsTable;

    private final JComboBox<String> colorScopeCombo = new JComboBox<>(new String[] { "Area (Block)", "Whole Zone" });
    private final JComboBox<String> colorTargetCombo = new JComboBox<>();
    private final JComboBox<String> noticeZoneCombo = new JComboBox<>();
    private final JTextField noticeMessageField = new JTextField(24);

    private final JComboBox<Block> assignBlockCombo = new JComboBox<>();
    private final JComboBox<Cleaner> cleanerCombo = new JComboBox<>();
    private final JButton assignButton = new JButton("Assign Cleaner");

    private final DefaultTableModel tasksModel;
    private final JTable tasksTable;

    public OfficerPanel(AuthService authService,
                        BlockService blockService,
                        ReportService reportService,
                        TaskService taskService,
                        AppClock clock,
                        MainFrame mainFrame) {
        this.authService = authService;
        this.blockService = blockService;
        this.reportService = reportService;
        this.taskService = taskService;
        this.clock = clock;
        this.mainFrame = mainFrame;

        String[] reportCols = {
            "ID", "Area", "Zone", "Score", "Type", "Pts", "Reporter", "Phone", "Location", "Description", "Submitted"
        };
        this.pendingReportsModel = new DefaultTableModel(reportCols, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        this.pendingReportsTable = new JTable(pendingReportsModel);
        this.pendingReportsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        TableHelper.configureColumns(
                pendingReportsTable,
                new int[] { 62, 108, 105, 86, 92, 34, 96, 96, 115, 165, 122 },
                new int[] { 55, 85, 80, 74, 78, 30, 78, 82, 85, 115, 112 });

        String[] taskCols = {
            "Task ID", "Area", "Zone", "Cleaner", "State", "Checklist", "Assigned", "Completed", "Officer Note"
        };
        this.tasksModel = new DefaultTableModel(taskCols, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        this.tasksTable = new JTable(tasksModel);
        this.tasksTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        TableHelper.configureColumns(
                tasksTable,
                new int[] { 70, 118, 112, 115, 155, 68, 120, 120, 175 },
                new int[] { 60, 90, 85, 90, 120, 60, 105, 105, 105 });

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        setBackground(new Color(246, 248, 250));

        buildUi();
    }

    private void buildUi() {
        JPanel topBar = new JPanel(new BorderLayout(12, 6));
        topBar.setBackground(Color.WHITE);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 216, 222)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        summaryArea.setEditable(false);
        summaryArea.setOpaque(false);
        summaryArea.setLineWrap(true);
        summaryArea.setWrapStyleWord(true);
        summaryArea.setFont(new Font("SansSerif", Font.BOLD, 13));

        statusFeedbackArea.setEditable(false);
        statusFeedbackArea.setOpaque(false);
        statusFeedbackArea.setLineWrap(true);
        statusFeedbackArea.setWrapStyleWord(true);
        statusFeedbackArea.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statusFeedbackArea.setForeground(new Color(22, 101, 52));

        JButton advanceDayBtn = new JButton("Advance 1 day (demo)");
        advanceDayBtn.addActionListener(e -> handleAdvanceDays(1));
        JButton resetDemoBtn = new JButton("Reset demo data");
        resetDemoBtn.addActionListener(e -> handleResetDemoData());

        JPanel leftInfo = new JPanel(new BorderLayout(4, 4));
        leftInfo.setOpaque(false);
        leftInfo.add(summaryArea, BorderLayout.NORTH);
        leftInfo.add(statusFeedbackArea, BorderLayout.SOUTH);

        JPanel rightAction = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightAction.setOpaque(false);
        rightAction.add(advanceDayBtn);
        rightAction.add(resetDemoBtn);

        topBar.add(leftInfo, BorderLayout.CENTER);
        topBar.add(rightAction, BorderLayout.EAST);

        // Manual Zone / Area color & custom zone notice bar (no automatic color changes)
        JPanel controlBar = new JPanel(new GridLayout(2, 1, 0, 4));
        controlBar.setBackground(Color.WHITE);
        controlBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Zone / Area Color Control & Custom Zone Notice"),
                BorderFactory.createEmptyBorder(4, 8, 6, 8)));

        JPanel colorRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        colorRow.setOpaque(false);
        colorScopeCombo.addActionListener(e -> populateColorTargetCombo());
        JButton redBtn = makeColorButton("Set Red", BlockStatus.RED);
        redBtn.addActionListener(e -> handleSetColor(BlockStatus.RED));
        JButton yellowBtn = makeColorButton("Set Yellow", BlockStatus.YELLOW);
        yellowBtn.addActionListener(e -> handleSetColor(BlockStatus.YELLOW));
        JButton greenBtn = makeColorButton("Set Green", BlockStatus.GREEN);
        greenBtn.addActionListener(e -> handleSetColor(BlockStatus.GREEN));

        colorRow.add(new JLabel("Scope:"));
        colorRow.add(colorScopeCombo);
        colorRow.add(new JLabel("Target:"));
        colorRow.add(colorTargetCombo);
        colorRow.add(redBtn);
        colorRow.add(yellowBtn);
        colorRow.add(greenBtn);

        JPanel messageRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        messageRow.setOpaque(false);
        JButton sendMsgBtn = new JButton("Send Message");
        sendMsgBtn.addActionListener(e -> handleSendZoneMessage());
        JButton clearMsgBtn = new JButton("Clear Notice");
        clearMsgBtn.addActionListener(e -> handleClearZoneMessage());

        messageRow.add(new JLabel("Custom Message Zone:"));
        messageRow.add(noticeZoneCombo);
        messageRow.add(new JLabel("Message:"));
        messageRow.add(noticeMessageField);
        messageRow.add(sendMsgBtn);
        messageRow.add(clearMsgBtn);

        controlBar.add(colorRow);
        controlBar.add(messageRow);

        JPanel northContainer = new JPanel(new BorderLayout(0, 8));
        northContainer.setOpaque(false);
        northContainer.add(topBar, BorderLayout.NORTH);
        northContainer.add(controlBar, BorderLayout.SOUTH);

        // Pending reports panel
        JPanel reportsSection = new JPanel(new BorderLayout(6, 6));
        reportsSection.setBackground(Color.WHITE);
        reportsSection.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Pending Resident Reports (Verify to review & score; Officer sets area/zone colors manually)"),
                BorderFactory.createEmptyBorder(6, 8, 8, 8)));
        reportsSection.add(new JScrollPane(pendingReportsTable), BorderLayout.CENTER);

        JPanel reportActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        reportActions.setOpaque(false);
        JButton verifyBtn = new JButton("Verify Selected Report");
        verifyBtn.addActionListener(e -> handleVerifyReport());
        JButton rejectBtn = new JButton("Reject Selected Report");
        rejectBtn.addActionListener(e -> handleRejectReport());
        reportActions.add(verifyBtn);
        reportActions.add(rejectBtn);
        reportsSection.add(reportActions, BorderLayout.SOUTH);

        // Tasks panel + cleaner assignment bar
        JPanel tasksSection = new JPanel(new BorderLayout(6, 6));
        tasksSection.setBackground(Color.WHITE);
        tasksSection.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Cleaning Tasks (Assign cleaners & approve tasks; change area colors anytime above without 7-day wait)"),
                BorderFactory.createEmptyBorder(6, 8, 8, 8)));

        JPanel assignBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        assignBar.setOpaque(false);
        assignBar.add(new JLabel("Area:"));
        assignBar.add(assignBlockCombo);
        assignBar.add(new JLabel("Cleaner:"));
        assignBar.add(cleanerCombo);
        assignButton.addActionListener(e -> handleAssignTask());
        assignBar.add(assignButton);
        tasksSection.add(assignBar, BorderLayout.NORTH);

        tasksSection.add(new JScrollPane(tasksTable), BorderLayout.CENTER);

        JPanel taskActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        taskActions.setOpaque(false);
        JButton approveBtn = new JButton("Approve Completed Task");
        approveBtn.addActionListener(e -> handleApproveTask());
        JButton sendBackBtn = new JButton("Send back to cleaner");
        sendBackBtn.addActionListener(e -> handleSendBackTask());
        taskActions.add(approveBtn);
        taskActions.add(sendBackBtn);
        tasksSection.add(taskActions, BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, reportsSection, tasksSection);
        splitPane.setResizeWeight(0.44);
        splitPane.setDividerLocation(172);

        add(northContainer, BorderLayout.NORTH);
        add(splitPane, BorderLayout.CENTER);
    }

    private JButton makeColorButton(String label, BlockStatus status) {
        JButton btn = new JButton(label);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setBackground(UiStyle.statusColor(status));
        btn.setForeground(UiStyle.statusTextColor(status));
        btn.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        return btn;
    }

    public void setOfficer(Officer officer) {
        this.currentOfficer = officer;
        refresh();
    }

    public void refresh() {
        ArrayList<Report> pending = reportService.getPendingReports();
        int redCount = blockService.countBlocksByStatus(BlockStatus.RED);
        int yellowCount = blockService.countBlocksByStatus(BlockStatus.YELLOW);
        int openTasks = taskService.getOpenTasks().size();

        summaryArea.setText(String.format(
                "Pending Reports: %d  |  High-risk Areas: %d  |  Cleaned/Careful Areas: %d  |  Open Tasks: %d  |  Demo Clock: %s (+%d days)",
                pending.size(),
                redCount,
                yellowCount,
                openTasks,
                AppClock.formatDateTime(clock.now()),
                clock.getOffsetDays()));

        populatePendingReportsTable(pending);
        populateAssignmentCombos();
        populateColorAndNoticeCombos();
        populateTasksTable();
        mainFrame.refreshHeaderClock();
    }

    private void populateColorAndNoticeCombos() {
        String prevTarget = (String) colorTargetCombo.getSelectedItem();
        populateColorTargetCombo();
        if (prevTarget != null) {
            colorTargetCombo.setSelectedItem(prevTarget);
        }

        String prevNoticeZone = (String) noticeZoneCombo.getSelectedItem();
        noticeZoneCombo.removeAllItems();
        noticeZoneCombo.addItem("All Zones");
        for (Zone zone : blockService.getZones()) {
            noticeZoneCombo.addItem(zone.getName());
        }
        if (prevNoticeZone != null) {
            noticeZoneCombo.setSelectedItem(prevNoticeZone);
        }
    }

    private void populateColorTargetCombo() {
        colorTargetCombo.removeAllItems();
        boolean zoneScope = "Whole Zone".equals(colorScopeCombo.getSelectedItem());
        if (zoneScope) {
            for (Zone zone : blockService.getZones()) {
                colorTargetCombo.addItem(zone.getName());
            }
        } else {
            for (Block block : blockService.getAllBlocks()) {
                colorTargetCombo.addItem(block.getName());
            }
        }
    }

    private void populatePendingReportsTable(ArrayList<Report> pending) {
        pendingReportsModel.setRowCount(0);
        for (Report report : pending) {
            Block block = blockService.findBlockById(report.getBlockId());
            Zone zone = blockService.findZoneForBlock(block);
            User reporter = authService.findUserById(report.getReporterId());
            String scoreLabel = block != null
                    ? blockService.calculateScore(block) + "/6 (" + block.getStatus().name() + ")"
                    : "-";
            pendingReportsModel.addRow(new Object[] {
                report.getId(),
                block != null ? block.getName() : report.getBlockId(),
                zone != null ? zone.getName() : "-",
                scoreLabel,
                report.getReportTypeLabel(),
                report.getRiskPoints(),
                reporter != null ? reporter.getName() : report.getReporterId(),
                reporter != null ? reporter.getPhone() : "-",
                report.getLocationDetails().isBlank() ? "-" : report.getLocationDetails(),
                report.getDescription(),
                AppClock.formatDateTime(report.getCreatedAt())
            });
        }
    }

    private void populateAssignmentCombos() {
        assignBlockCombo.removeAllItems();
        for (Block block : blockService.getAllBlocks()) {
            if (block.getStatus() == BlockStatus.RED) {
                assignBlockCombo.addItem(block);
            }
        }
        for (Block block : blockService.getAllBlocks()) {
            if (block.getStatus() != BlockStatus.RED) {
                assignBlockCombo.addItem(block);
            }
        }

        cleanerCombo.removeAllItems();
        for (Cleaner cleaner : authService.getAllCleaners()) {
            cleanerCombo.addItem(cleaner);
        }

        boolean canAssign = assignBlockCombo.getItemCount() > 0 && cleanerCombo.getItemCount() > 0;
        assignButton.setEnabled(canAssign);
    }

    private void populateTasksTable() {
        tasksModel.setRowCount(0);
        ArrayList<CleaningTask> allTasks = taskService.getAllTasks();
        for (int i = allTasks.size() - 1; i >= 0; i--) {
            CleaningTask task = allTasks.get(i);
            Block block = blockService.findBlockById(task.getBlockId());
            Zone zone = blockService.findZoneForBlock(block);
            User cleaner = authService.findUserById(task.getCleanerId());
            int checkedCount = (task.isAreaCleaned() ? 1 : 0)
                    + (task.isAntiMosquitoSprayDone() ? 1 : 0)
                    + (task.isStandingWaterRemoved() ? 1 : 0);

            tasksModel.addRow(new Object[] {
                task.getId(),
                block != null ? block.getName() : task.getBlockId(),
                zone != null ? zone.getName() : "-",
                cleaner != null ? cleaner.getName() : task.getCleanerId(),
                task.getState().getDisplayName(),
                checkedCount + "/3",
                AppClock.formatDateTime(task.getAssignedAt()),
                task.getCompletedAt() != null ? AppClock.formatDateTime(task.getCompletedAt()) : "-",
                task.getOfficerNote()
            });
        }
    }

    private void handleSetColor(BlockStatus targetStatus) {
        String targetName = (String) colorTargetCombo.getSelectedItem();
        if (targetName == null) {
            showWarning("Select an area or zone first.");
            return;
        }
        boolean zoneScope = "Whole Zone".equals(colorScopeCombo.getSelectedItem());
        try {
            if (zoneScope) {
                blockService.setZoneStatus(currentOfficer, targetName, targetStatus);
                statusFeedbackArea.setForeground(new Color(22, 101, 52));
                statusFeedbackArea.setText("Changed entire " + targetName + " zone to "
                        + targetStatus.getDisplayName() + ".");
            } else {
                blockService.setBlockStatus(currentOfficer, targetName, targetStatus);
                statusFeedbackArea.setForeground(new Color(22, 101, 52));
                statusFeedbackArea.setText("Changed " + targetName + " to "
                        + targetStatus.getDisplayName() + ".");
            }
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleSendZoneMessage() {
        String zoneTarget = (String) noticeZoneCombo.getSelectedItem();
        String message = noticeMessageField.getText();
        if (zoneTarget == null) {
            showWarning("Select a zone for your message.");
            return;
        }
        try {
            if ("All Zones".equals(zoneTarget)) {
                blockService.sendMessageToAllZones(currentOfficer, message);
                statusFeedbackArea.setText("Sent custom notice to all Dhaka zones.");
            } else {
                blockService.sendZoneMessage(currentOfficer, zoneTarget, message);
                statusFeedbackArea.setText("Sent custom notice to " + zoneTarget + " zone.");
            }
            statusFeedbackArea.setForeground(new Color(22, 101, 52));
            noticeMessageField.setText("");
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleClearZoneMessage() {
        String zoneTarget = (String) noticeZoneCombo.getSelectedItem();
        if (zoneTarget == null) {
            return;
        }
        try {
            if ("All Zones".equals(zoneTarget)) {
                for (Zone zone : blockService.getZones()) {
                    blockService.clearZoneMessage(currentOfficer, zone.getName());
                }
                statusFeedbackArea.setText("Cleared custom notices across all Dhaka zones.");
            } else {
                blockService.clearZoneMessage(currentOfficer, zoneTarget);
                statusFeedbackArea.setText("Cleared custom notice for " + zoneTarget + " zone.");
            }
            statusFeedbackArea.setForeground(new Color(146, 64, 14));
            noticeMessageField.setText("");
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleAdvanceDays(int days) {
        blockService.advanceClockDays(days);
        refresh();
        statusFeedbackArea.setForeground(new Color(22, 101, 52));
        statusFeedbackArea.setText("Demo clock advanced " + days + " day"
                + (days == 1 ? "" : "s") + " (now +" + clock.getOffsetDays()
                + " days). Area & zone colors stay as set by Officer.");
    }

    private void handleResetDemoData() {
        int choice = JOptionPane.showConfirmDialog(
                this,
                "Reset all demo reports, cleaning tasks, and areas back to the initial seed state "
                        + "and set the demo clock offset back to 0 days?",
                "Confirm Reset Demo Data",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        blockService.resetDemoData();
        mainFrame.onDemoDataReset();
        if (currentOfficer != null) {
            com.denguewatch.model.User refreshed = authService.findUserById(currentOfficer.getId());
            if (refreshed instanceof Officer refreshedOfficer) {
                currentOfficer = refreshedOfficer;
            }
        }
        refresh();
        statusFeedbackArea.setForeground(new Color(22, 101, 52));
        statusFeedbackArea.setText("Demo data reset to initial state. Demo clock offset is now 0 days.");
    }

    private void handleVerifyReport() {
        int row = pendingReportsTable.getSelectedRow();
        if (row < 0) {
            showWarning("Select a pending report to verify.");
            return;
        }
        String reportId = (String) pendingReportsModel.getValueAt(row, 0);
        Report report = reportService.findReportById(reportId);
        if (report == null) {
            return;
        }

        try {
            reportService.verifyReport(currentOfficer, reportId);
            Block updated = blockService.requireBlock(report.getBlockId());
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
            statusFeedbackArea.setForeground(new Color(22, 101, 52));
            statusFeedbackArea.setText("Verified report " + reportId + " for " + updated.getName()
                    + " (14-day score: " + blockService.calculateScore(updated)
                    + "). Use Set Red / Yellow / Green to change color anytime.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleRejectReport() {
        int row = pendingReportsTable.getSelectedRow();
        if (row < 0) {
            showWarning("Select a pending report to reject.");
            return;
        }
        String reportId = (String) pendingReportsModel.getValueAt(row, 0);
        String note = JOptionPane.showInputDialog(
                this,
                "Optional reason for rejecting report " + reportId + ":",
                "Reject Report",
                JOptionPane.PLAIN_MESSAGE);
        if (note == null) {
            return;
        }
        if (note.isBlank()) {
            note = "Could not verify";
        }

        try {
            reportService.rejectReport(currentOfficer, reportId, note);
            refresh();
            statusFeedbackArea.setForeground(new Color(146, 64, 14));
            statusFeedbackArea.setText("Rejected report " + reportId + ".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleAssignTask() {
        Block block = (Block) assignBlockCombo.getSelectedItem();
        Cleaner cleaner = (Cleaner) cleanerCombo.getSelectedItem();
        if (block == null || cleaner == null) {
            showWarning("Select both an area and a cleaner.");
            return;
        }
        try {
            CleaningTask task = taskService.assignTask(currentOfficer, block.getId(), cleaner.getId());
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
            statusFeedbackArea.setForeground(new Color(22, 101, 52));
            statusFeedbackArea.setText("Assigned task " + task.getId() + " for "
                    + block.getName() + " to " + cleaner.getName() + ".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleApproveTask() {
        int row = tasksTable.getSelectedRow();
        if (row < 0) {
            showWarning("Select a Done task to approve.");
            return;
        }
        String taskId = (String) tasksModel.getValueAt(row, 0);
        try {
            taskService.approveTask(currentOfficer, taskId, "Approved by officer");
            CleaningTask approved = taskService.findTaskById(taskId);
            Block block = blockService.requireBlock(approved.getBlockId());
            refresh();
            mainFrame.refreshMapAfterOfficerChange();
            statusFeedbackArea.setForeground(new Color(22, 101, 52));
            statusFeedbackArea.setText("Approved task " + taskId + " for " + block.getName()
                    + ". No 7-day wait required — change area or zone color anytime.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void handleSendBackTask() {
        int row = tasksTable.getSelectedRow();
        if (row < 0) {
            showWarning("Select a Done task to send back to the cleaner.");
            return;
        }
        String taskId = (String) tasksModel.getValueAt(row, 0);
        String note = JOptionPane.showInputDialog(
                this,
                "Reason for sending task " + taskId + " back to cleaner:",
                "Send back to cleaner",
                JOptionPane.PLAIN_MESSAGE);
        if (note == null) {
            return;
        }
        if (note.isBlank()) {
            note = "Please re-check standing water and spray again";
        }
        try {
            taskService.sendBackTask(currentOfficer, taskId, note);
            refresh();
            statusFeedbackArea.setForeground(new Color(146, 64, 14));
            statusFeedbackArea.setText("Sent task " + taskId + " back to cleaner.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showWarning(ex.getMessage());
        }
    }

    private void showWarning(String message) {
        JOptionPane.showMessageDialog(this, message, "Officer Action", JOptionPane.WARNING_MESSAGE);
    }
}
