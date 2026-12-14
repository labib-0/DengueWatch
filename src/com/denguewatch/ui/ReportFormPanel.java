package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.Report;
import com.denguewatch.model.ReportState;
import com.denguewatch.model.ReportType;
import com.denguewatch.model.Resident;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.ReportService;
import com.denguewatch.util.AppClock;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Guided step-by-step "Report a problem" flow (one question per step with Back),
 * plus the resident's "My reports" status list.
 */
public class ReportFormPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private static final String STEP_GUEST = "STEP_GUEST";
    private static final String STEP_TYPE = "STEP_TYPE";
    private static final String STEP_WHERE = "STEP_WHERE";
    private static final String STEP_DESCRIPTION = "STEP_DESCRIPTION";
    private static final String STEP_CONFIRM = "STEP_CONFIRM";
    private static final String VIEW_MY_REPORTS = "VIEW_MY_REPORTS";

    private final ReportService reportService;
    private final BlockService blockService;
    private final MainFrame mainFrame;

    private Resident currentResident;
    private ReportType selectedReportType = ReportType.CASE;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardContainer = new JPanel(cardLayout);

    // Step 2 (Where?)
    private final JComboBox<Block> blockCombo = new JComboBox<>();
    private final JTextField locationField = new JTextField();

    // Step 3 (Description + Send)
    private final JLabel selectedSummaryLabel = new JLabel();
    private final JTextArea descriptionArea = new JTextArea(4, 28);
    private final JTextArea errorArea = UiStyle.makeWrappedText(" ", UiStyle.BODY_FONT, UiStyle.STATUS_RED);

    // Step 4 (Confirmation)
    private final JTextArea confirmSubtext = UiStyle.makeWrappedText(" ", UiStyle.BODY_FONT, UiStyle.TEXT_MUTED);

    // My reports table
    private final DefaultTableModel myReportsModel;
    private final JTable myReportsTable;

    public ReportFormPanel(ReportService reportService,
                           BlockService blockService,
                           MainFrame mainFrame) {
        this.reportService = reportService;
        this.blockService = blockService;
        this.mainFrame = mainFrame;

        String[] columns = { "Area", "Type", "Description", "Sent", "Status", "Officer note" };
        this.myReportsModel = new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        this.myReportsTable = new JTable(myReportsModel);
        this.myReportsTable.setFont(UiStyle.BODY_FONT);
        TableHelper.configureColumns(
                myReportsTable,
                new int[] { 130, 140, 320, 145, 130, 180 },
                new int[] { 100, 105, 180, 120, 105, 110 });
        this.myReportsTable.setRowHeight(30);

        configureBlockComboRenderer();

        setLayout(new BorderLayout());
        setBackground(UiStyle.PAGE_BG);

        cardContainer.setOpaque(false);
        cardContainer.add(buildGuestPromptCard(), STEP_GUEST);
        cardContainer.add(buildTypeStepCard(), STEP_TYPE);
        cardContainer.add(buildWhereStepCard(), STEP_WHERE);
        cardContainer.add(buildDescriptionStepCard(), STEP_DESCRIPTION);
        cardContainer.add(buildConfirmStepCard(), STEP_CONFIRM);
        cardContainer.add(buildMyReportsView(), VIEW_MY_REPORTS);

        add(cardContainer, BorderLayout.CENTER);
    }

    private JPanel wrapCenteredCard(JPanel inner, int width, int height) {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(UiStyle.PAGE_BG);

        inner.setBackground(Color.WHITE);
        inner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(28, 32, 28, 32)));
        inner.setPreferredSize(new Dimension(width, height));
        outer.add(inner);
        return outer;
    }

    private JPanel buildGuestPromptCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Please log in first");
        title.setFont(UiStyle.TITLE_FONT);
        title.setForeground(UiStyle.BRAND_NAVY);
        title.setAlignmentX(LEFT_ALIGNMENT);

        JTextArea msg = UiStyle.makeWrappedText(
                "To report dengue or standing water, please log in or create a resident account first.",
                UiStyle.BODY_FONT, UiStyle.TEXT_MUTED);
        msg.setAlignmentX(LEFT_ALIGNMENT);

        JButton loginBtn = new JButton("Log in");
        UiStyle.stylePrimaryButton(loginBtn, 46);
        loginBtn.setAlignmentX(LEFT_ALIGNMENT);
        loginBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        loginBtn.addActionListener(e -> mainFrame.showLoginScreen());

        JButton backBtn = new JButton("Back to map");
        UiStyle.styleSecondaryButton(backBtn, 42);
        backBtn.setAlignmentX(LEFT_ALIGNMENT);
        backBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        backBtn.addActionListener(e -> mainFrame.showMapScreen());

        card.add(title);
        card.add(Box.createVerticalStrut(10));
        card.add(msg);
        card.add(Box.createVerticalStrut(24));
        card.add(loginBtn);
        card.add(Box.createVerticalStrut(10));
        card.add(backBtn);
        card.add(Box.createVerticalGlue());

        return wrapCenteredCard(card, 480, 290);
    }

    private JPanel buildTypeStepCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel step = new JLabel("Step 1 of 3");
        step.setFont(UiStyle.BODY_FONT);
        step.setForeground(UiStyle.TEXT_MUTED);
        step.setAlignmentX(LEFT_ALIGNMENT);

        JLabel title = new JLabel("What is the problem?");
        title.setFont(UiStyle.TITLE_FONT);
        title.setForeground(UiStyle.TEXT_DARK);
        title.setAlignmentX(LEFT_ALIGNMENT);

        JButton caseBtn = makeLargeChoiceButton(
                "Someone has dengue",
                "Confirmed or suspected dengue fever near you");
        caseBtn.addActionListener(e -> {
            selectedReportType = ReportType.CASE;
            cardLayout.show(cardContainer, STEP_WHERE);
        });

        JButton siteBtn = makeLargeChoiceButton(
                "Standing water / mosquito breeding",
                "Stagnant water in drains, pots, tires, or rooftops");
        siteBtn.addActionListener(e -> {
            selectedReportType = ReportType.BREEDING_SITE;
            cardLayout.show(cardContainer, STEP_WHERE);
        });

        JButton backBtn = new JButton("Back");
        UiStyle.styleSecondaryButton(backBtn, 42);
        backBtn.setAlignmentX(LEFT_ALIGNMENT);
        backBtn.addActionListener(e -> mainFrame.showMapScreen());

        card.add(step);
        card.add(Box.createVerticalStrut(4));
        card.add(title);
        card.add(Box.createVerticalStrut(20));
        card.add(caseBtn);
        card.add(Box.createVerticalStrut(12));
        card.add(siteBtn);
        card.add(Box.createVerticalGlue());
        card.add(backBtn);

        return wrapCenteredCard(card, 520, 380);
    }

    private JButton makeLargeChoiceButton(String heading, String subtext) {
        JButton btn = new JButton("<html><b>" + heading + "</b><br/><span style='font-size:12px;color:#475569'>"
                + subtext + "</span></html>");
        btn.setFont(new Font("SansSerif", Font.PLAIN, 16));
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBackground(new Color(248, 250, 252));
        btn.setOpaque(true);
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(185, 198, 212)),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)));
        btn.setAlignmentX(LEFT_ALIGNMENT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
        btn.setPreferredSize(new Dimension(440, 76));
        return btn;
    }

    private JPanel buildWhereStepCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel step = new JLabel("Step 2 of 3");
        step.setFont(UiStyle.BODY_FONT);
        step.setForeground(UiStyle.TEXT_MUTED);
        step.setAlignmentX(LEFT_ALIGNMENT);

        JLabel title = new JLabel("Where is the problem?");
        title.setFont(UiStyle.TITLE_FONT);
        title.setForeground(UiStyle.TEXT_DARK);
        title.setAlignmentX(LEFT_ALIGNMENT);

        JLabel areaLabel = new JLabel("Area");
        areaLabel.setFont(UiStyle.BODY_BOLD);
        areaLabel.setAlignmentX(LEFT_ALIGNMENT);

        blockCombo.setFont(UiStyle.BODY_FONT);
        blockCombo.setAlignmentX(LEFT_ALIGNMENT);
        blockCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        blockCombo.setPreferredSize(new Dimension(440, 42));

        JLabel landmarkLabel = new JLabel("Street or landmark (optional, seen only by city officers)");
        landmarkLabel.setFont(UiStyle.BODY_BOLD);
        landmarkLabel.setAlignmentX(LEFT_ALIGNMENT);

        locationField.setFont(UiStyle.BODY_FONT);
        locationField.setAlignmentX(LEFT_ALIGNMENT);
        locationField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        locationField.setPreferredSize(new Dimension(440, 42));

        JPanel navRow = new JPanel(new BorderLayout(12, 0));
        navRow.setOpaque(false);
        navRow.setAlignmentX(LEFT_ALIGNMENT);
        navRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

        JButton backBtn = new JButton("Back");
        UiStyle.styleSecondaryButton(backBtn, 44);
        backBtn.addActionListener(e -> cardLayout.show(cardContainer, STEP_TYPE));

        JButton nextBtn = new JButton("Next");
        UiStyle.stylePrimaryButton(nextBtn, 44);
        nextBtn.addActionListener(e -> {
            updateStep3Summary();
            errorArea.setText(" ");
            cardLayout.show(cardContainer, STEP_DESCRIPTION);
        });

        navRow.add(backBtn, BorderLayout.WEST);
        navRow.add(nextBtn, BorderLayout.EAST);

        card.add(step);
        card.add(Box.createVerticalStrut(4));
        card.add(title);
        card.add(Box.createVerticalStrut(18));
        card.add(areaLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(blockCombo);
        card.add(Box.createVerticalStrut(14));
        card.add(landmarkLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(locationField);
        card.add(Box.createVerticalGlue());
        card.add(navRow);

        return wrapCenteredCard(card, 520, 380);
    }

    private JPanel buildDescriptionStepCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel step = new JLabel("Step 3 of 3");
        step.setFont(UiStyle.BODY_FONT);
        step.setForeground(UiStyle.TEXT_MUTED);
        step.setAlignmentX(LEFT_ALIGNMENT);

        JLabel title = new JLabel("Add a short description");
        title.setFont(UiStyle.TITLE_FONT);
        title.setForeground(UiStyle.TEXT_DARK);
        title.setAlignmentX(LEFT_ALIGNMENT);

        selectedSummaryLabel.setFont(UiStyle.BODY_FONT);
        selectedSummaryLabel.setForeground(UiStyle.TEXT_MUTED);
        selectedSummaryLabel.setAlignmentX(LEFT_ALIGNMENT);

        descriptionArea.setFont(UiStyle.BODY_FONT);
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        descriptionArea.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JScrollPane descScroll = new JScrollPane(descriptionArea);
        descScroll.setAlignmentX(LEFT_ALIGNMENT);
        descScroll.setPreferredSize(new Dimension(440, 120));
        descScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 130));

        errorArea.setAlignmentX(LEFT_ALIGNMENT);

        JPanel navRow = new JPanel(new BorderLayout(12, 0));
        navRow.setOpaque(false);
        navRow.setAlignmentX(LEFT_ALIGNMENT);
        navRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

        JButton backBtn = new JButton("Back");
        UiStyle.styleSecondaryButton(backBtn, 44);
        backBtn.addActionListener(e -> cardLayout.show(cardContainer, STEP_WHERE));

        JButton sendBtn = new JButton("Send");
        UiStyle.stylePrimaryButton(sendBtn, 44);
        sendBtn.addActionListener(e -> handleSend());

        navRow.add(backBtn, BorderLayout.WEST);
        navRow.add(sendBtn, BorderLayout.EAST);

        card.add(step);
        card.add(Box.createVerticalStrut(4));
        card.add(title);
        card.add(Box.createVerticalStrut(6));
        card.add(selectedSummaryLabel);
        card.add(Box.createVerticalStrut(14));
        card.add(descScroll);
        card.add(Box.createVerticalStrut(8));
        card.add(errorArea);
        card.add(Box.createVerticalGlue());
        card.add(navRow);

        return wrapCenteredCard(card, 520, 400);
    }

    private JPanel buildConfirmStepCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel title = new JLabel(UiStyle.checkSymbol(UiStyle.TITLE_FONT) + "  Sent. An officer will check it.");
        title.setFont(UiStyle.TITLE_FONT);
        title.setForeground(UiStyle.STATUS_GREEN);
        title.setAlignmentX(LEFT_ALIGNMENT);

        confirmSubtext.setAlignmentX(LEFT_ALIGNMENT);

        JButton myReportsBtn = new JButton("View My reports");
        UiStyle.stylePrimaryButton(myReportsBtn, 46);
        myReportsBtn.setAlignmentX(LEFT_ALIGNMENT);
        myReportsBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        myReportsBtn.addActionListener(e -> showMyReports());

        JButton mapBtn = new JButton("Back to map");
        UiStyle.styleSecondaryButton(mapBtn, 42);
        mapBtn.setAlignmentX(LEFT_ALIGNMENT);
        mapBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        mapBtn.addActionListener(e -> mainFrame.showMapScreen());

        card.add(title);
        card.add(Box.createVerticalStrut(10));
        card.add(confirmSubtext);
        card.add(Box.createVerticalStrut(24));
        card.add(myReportsBtn);
        card.add(Box.createVerticalStrut(10));
        card.add(mapBtn);
        card.add(Box.createVerticalGlue());

        return wrapCenteredCard(card, 500, 300);
    }

    private JPanel buildMyReportsView() {
        JPanel page = new JPanel(new BorderLayout(12, 12));
        page.setBackground(UiStyle.PAGE_BG);
        page.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);

        JLabel heading = new JLabel("My reports");
        heading.setFont(UiStyle.TITLE_FONT);
        heading.setForeground(UiStyle.TEXT_DARK);

        JButton backToMapBtn = new JButton("Back to map");
        UiStyle.styleSecondaryButton(backToMapBtn, 42);
        backToMapBtn.addActionListener(e -> mainFrame.showMapScreen());

        topRow.add(heading, BorderLayout.WEST);
        topRow.add(backToMapBtn, BorderLayout.EAST);

        JPanel tableWrap = new JPanel(new BorderLayout());
        tableWrap.setBackground(Color.WHITE);
        tableWrap.setBorder(BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT));
        tableWrap.add(new JScrollPane(myReportsTable), BorderLayout.CENTER);

        page.add(topRow, BorderLayout.NORTH);
        page.add(tableWrap, BorderLayout.CENTER);
        return page;
    }

    public void startWizard(Resident resident, Block preselectedBlock) {
        this.currentResident = resident;
        refreshBlockCombo(preselectedBlock);
        locationField.setText("");
        descriptionArea.setText("");
        errorArea.setText(" ");

        if (resident == null) {
            cardLayout.show(cardContainer, STEP_GUEST);
        } else {
            cardLayout.show(cardContainer, STEP_TYPE);
        }
    }

    public void showMyReports(Resident resident) {
        this.currentResident = resident;
        showMyReports();
    }

    private void showMyReports() {
        refreshMyReportsTable();
        cardLayout.show(cardContainer, VIEW_MY_REPORTS);
    }

    private void configureBlockComboRenderer() {
        blockCombo.setRenderer(new javax.swing.DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list,
                                                                   Object value,
                                                                   int index,
                                                                   boolean isSelected,
                                                                   boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Block block) {
                    String homeId = currentResident != null ? currentResident.getMyAreaBlockId() : null;
                    if (homeId != null && block.getId().equals(homeId)) {
                        setText("My current location (" + block.getName() + ")");
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else {
                        setText(block.getName());
                    }
                }
                return this;
            }
        });
    }

    private void refreshBlockCombo(Block preselected) {
        blockCombo.removeAllItems();
        String homeId = currentResident != null ? currentResident.getMyAreaBlockId() : null;
        Block homeBlock = homeId != null ? blockService.findBlockById(homeId) : null;
        if (homeBlock != null) {
            blockCombo.addItem(homeBlock);
        }
        for (Block block : blockService.getAllBlocks()) {
            if (homeBlock != null && block.getId().equals(homeBlock.getId())) {
                continue;
            }
            blockCombo.addItem(block);
        }

        Block target = preselected != null ? preselected : homeBlock;
        if (target != null) {
            for (int i = 0; i < blockCombo.getItemCount(); i++) {
                if (blockCombo.getItemAt(i).getId().equals(target.getId())) {
                    blockCombo.setSelectedIndex(i);
                    break;
                }
            }
        }
    }

    private void updateStep3Summary() {
        Block area = (Block) blockCombo.getSelectedItem();
        String kind = selectedReportType == ReportType.CASE
                ? "Someone has dengue"
                : "Standing water / mosquito breeding";
        String areaName = area != null ? area.getName() : "";
        selectedSummaryLabel.setText(kind + " in " + areaName);
    }

    private void handleSend() {
        if (currentResident == null) {
            cardLayout.show(cardContainer, STEP_GUEST);
            return;
        }
        Block selectedBlock = (Block) blockCombo.getSelectedItem();
        if (selectedBlock == null) {
            errorArea.setText("Please choose an area.");
            return;
        }
        try {
            reportService.submitReport(
                    currentResident,
                    selectedBlock.getId(),
                    selectedReportType,
                    locationField.getText(),
                    descriptionArea.getText());
            confirmSubtext.setText("Your report for " + selectedBlock.getName() + " has been received.");
            cardLayout.show(cardContainer, STEP_CONFIRM);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            errorArea.setText(ex.getMessage());
        }
    }

    private void refreshMyReportsTable() {
        myReportsModel.setRowCount(0);
        if (currentResident == null) {
            return;
        }
        ArrayList<Report> ownReports = reportService.getReportsByResident(currentResident.getId());
        for (int i = ownReports.size() - 1; i >= 0; i--) {
            Report report = ownReports.get(i);
            Block block = blockService.findBlockById(report.getBlockId());
            String areaLabel = block != null ? block.getName() : report.getBlockId();
            String typeLabel = (report instanceof com.denguewatch.model.CaseReport)
                    ? "Dengue case"
                    : "Standing water";
            String stateLabel = switch (report.getState()) {
                case PENDING -> "Waiting for review";
                case VERIFIED -> "Verified";
                case REJECTED -> "Not accepted";
            };
            myReportsModel.addRow(new Object[] {
                areaLabel,
                typeLabel,
                report.getDescription(),
                AppClock.formatDateTime(report.getCreatedAt()),
                stateLabel,
                report.getReviewNote()
            });
        }
    }
}
