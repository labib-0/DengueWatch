package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.TaskState;
import com.denguewatch.model.Zone;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.TaskService;
import com.denguewatch.util.AppClock;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Cleaning crew dashboard showing assigned cleaning tasks and the 3-step sanitation checklist.
 */
public class CleanerPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final TaskService taskService;
    private final BlockService blockService;

    private Cleaner currentCleaner;
    private String selectedTaskId;

    private final DefaultTableModel tasksModel;
    private final JTable tasksTable;

    private final JTextArea selectedTaskArea = new JTextArea("Select a task from the table");
    private final JTextArea officerNoteArea = new JTextArea(" ");
    private final JCheckBox cleanedCheck = new JCheckBox("1. Area cleaned (garbage & debris cleared)");
    private final JCheckBox sprayCheck = new JCheckBox("2. Anti-mosquito spray / larvicide applied");
    private final JCheckBox waterCheck = new JCheckBox("3. Standing water removed");
    private final JButton saveChecklistBtn = new JButton("Save Checklist Progress");
    private final JButton markDoneBtn = new JButton("Mark Task Done");
    private final JTextArea feedbackArea = new JTextArea(" ");

    public CleanerPanel(TaskService taskService, BlockService blockService) {
        this.taskService = taskService;
        this.blockService = blockService;

        String[] cols = {
            "Task ID", "Area", "Zone", "State", "Checklist", "Assigned", "Completed", "Officer Note"
        };
        this.tasksModel = new DefaultTableModel(cols, 0) {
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
                new int[] { 62, 105, 98, 82, 64, 115, 115, 175 },
                new int[] { 58, 95, 85, 76, 60, 112, 112, 120 });
        this.tasksTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        this.tasksTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedTaskIntoChecklist();
            }
        });

        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        setBackground(new Color(246, 248, 250));

        buildUi();
    }

    private void buildUi() {
        JPanel tablePanel = new JPanel(new BorderLayout(6, 6));
        tablePanel.setBackground(Color.WHITE);
        tablePanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("My Assigned Cleaning Tasks"),
                BorderFactory.createEmptyBorder(8, 10, 10, 10)));
        tablePanel.add(new JScrollPane(tasksTable), BorderLayout.CENTER);

        JPanel checklistCard = new JPanel();
        checklistCard.setLayout(new BoxLayout(checklistCard, BoxLayout.Y_AXIS));
        checklistCard.setBackground(Color.WHITE);
        checklistCard.setPreferredSize(new Dimension(345, 400));
        checklistCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Sanitation Checklist"),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));

        configureWrappedLabel(selectedTaskArea, 14, true, new Color(24, 34, 48));
        configureWrappedLabel(officerNoteArea, 12, false, new Color(146, 64, 14));
        configureWrappedLabel(feedbackArea, 12, false, new Color(22, 101, 52));

        cleanedCheck.setOpaque(false);
        sprayCheck.setOpaque(false);
        waterCheck.setOpaque(false);
        cleanedCheck.setAlignmentX(LEFT_ALIGNMENT);
        sprayCheck.setAlignmentX(LEFT_ALIGNMENT);
        waterCheck.setAlignmentX(LEFT_ALIGNMENT);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);

        saveChecklistBtn.addActionListener(e -> handleSaveChecklist());
        markDoneBtn.addActionListener(e -> handleMarkDone());
        buttons.add(saveChecklistBtn);
        buttons.add(markDoneBtn);

        checklistCard.add(selectedTaskArea);
        checklistCard.add(Box.createVerticalStrut(6));
        checklistCard.add(officerNoteArea);
        checklistCard.add(Box.createVerticalStrut(14));
        checklistCard.add(cleanedCheck);
        checklistCard.add(Box.createVerticalStrut(8));
        checklistCard.add(sprayCheck);
        checklistCard.add(Box.createVerticalStrut(8));
        checklistCard.add(waterCheck);
        checklistCard.add(Box.createVerticalStrut(18));
        checklistCard.add(buttons);
        checklistCard.add(Box.createVerticalStrut(12));
        checklistCard.add(feedbackArea);

        add(tablePanel, BorderLayout.CENTER);
        add(checklistCard, BorderLayout.EAST);
    }

    private void configureWrappedLabel(JTextArea area, int fontSize, boolean bold, Color fg) {
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, fontSize));
        area.setForeground(fg);
        area.setAlignmentX(LEFT_ALIGNMENT);
        area.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
    }

    public void setCleaner(Cleaner cleaner) {
        this.currentCleaner = cleaner;
        this.selectedTaskId = null;
        this.feedbackArea.setText(" ");
        refresh();
    }

    public void refresh() {
        tasksModel.setRowCount(0);
        if (currentCleaner == null) {
            return;
        }
        ArrayList<CleaningTask> myTasks = taskService.getTasksForCleaner(currentCleaner.getId());
        for (int i = myTasks.size() - 1; i >= 0; i--) {
            CleaningTask task = myTasks.get(i);
            Block block = blockService.findBlockById(task.getBlockId());
            Zone zone = blockService.findZoneForBlock(block);
            int checkedCount = (task.isAreaCleaned() ? 1 : 0)
                    + (task.isAntiMosquitoSprayDone() ? 1 : 0)
                    + (task.isStandingWaterRemoved() ? 1 : 0);
            tasksModel.addRow(new Object[] {
                task.getId(),
                block != null ? block.getName() : task.getBlockId(),
                zone != null ? zone.getName() : "-",
                task.getState().getDisplayName(),
                checkedCount + "/3",
                AppClock.formatDateTime(task.getAssignedAt()),
                task.getCompletedAt() != null ? AppClock.formatDateTime(task.getCompletedAt()) : "-",
                task.getOfficerNote()
            });
        }

        if (tasksModel.getRowCount() > 0) {
            int rowToSelect = 0;
            if (selectedTaskId != null) {
                for (int r = 0; r < tasksModel.getRowCount(); r++) {
                    if (selectedTaskId.equals(tasksModel.getValueAt(r, 0))) {
                        rowToSelect = r;
                        break;
                    }
                }
            }
            tasksTable.setRowSelectionInterval(rowToSelect, rowToSelect);
        } else {
            selectedTaskId = null;
            loadSelectedTaskIntoChecklist();
        }
    }

    private void loadSelectedTaskIntoChecklist() {
        int row = tasksTable.getSelectedRow();
        if (row < 0) {
            selectedTaskId = null;
            selectedTaskArea.setText("No tasks assigned");
            officerNoteArea.setText(" ");
            cleanedCheck.setSelected(false);
            sprayCheck.setSelected(false);
            waterCheck.setSelected(false);
            setChecklistEnabled(false);
            return;
        }

        selectedTaskId = (String) tasksModel.getValueAt(row, 0);
        CleaningTask task = taskService.findTaskById(selectedTaskId);
        if (task == null) {
            return;
        }

        Block block = blockService.findBlockById(task.getBlockId());
        Zone zone = blockService.findZoneForBlock(block);
        String areaText = block != null ? block.getName() : task.getBlockId();
        if (zone != null) {
            areaText += " (" + zone.getName() + ")";
        }
        selectedTaskArea.setText("Task " + task.getId() + " — " + areaText
                + "\nStatus: " + task.getState().getDisplayName());

        if (!task.getOfficerNote().isBlank()) {
            officerNoteArea.setText("Officer note: " + task.getOfficerNote());
        } else {
            officerNoteArea.setText(" ");
        }

        cleanedCheck.setSelected(task.isAreaCleaned());
        sprayCheck.setSelected(task.isAntiMosquitoSprayDone());
        waterCheck.setSelected(task.isStandingWaterRemoved());

        boolean editable = task.getState() == TaskState.ASSIGNED;
        setChecklistEnabled(editable);
    }

    private void setChecklistEnabled(boolean enabled) {
        cleanedCheck.setEnabled(enabled);
        sprayCheck.setEnabled(enabled);
        waterCheck.setEnabled(enabled);
        saveChecklistBtn.setEnabled(enabled);
        markDoneBtn.setEnabled(enabled);
    }

    private void handleSaveChecklist() {
        if (selectedTaskId == null) {
            return;
        }
        try {
            taskService.updateChecklist(
                    currentCleaner,
                    selectedTaskId,
                    cleanedCheck.isSelected(),
                    sprayCheck.isSelected(),
                    waterCheck.isSelected());
            feedbackArea.setForeground(new Color(22, 101, 52));
            feedbackArea.setText("Checklist progress saved for " + selectedTaskId + ".");
            refresh();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Checklist", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void handleMarkDone() {
        if (selectedTaskId == null) {
            return;
        }
        try {
            taskService.updateChecklist(
                    currentCleaner,
                    selectedTaskId,
                    cleanedCheck.isSelected(),
                    sprayCheck.isSelected(),
                    waterCheck.isSelected());
            taskService.markTaskDone(currentCleaner, selectedTaskId);
            feedbackArea.setForeground(new Color(22, 101, 52));
            feedbackArea.setText("Task " + selectedTaskId + " marked Done. Waiting for officer approval.");
            refresh();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JOptionPane.showMessageDialog(
                    this,
                    ex.getMessage(),
                    "Cannot Mark Done",
                    JOptionPane.WARNING_MESSAGE);
        }
    }
}
