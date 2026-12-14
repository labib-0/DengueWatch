package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Resident;
import com.denguewatch.model.TaskState;
import com.denguewatch.model.User;
import com.denguewatch.model.Zone;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.TaskService;
import com.denguewatch.storage.MapPositionStore;
import com.denguewatch.util.AppClock;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Calm, plain-language left panel for residents and guests.
 * Features live search-as-you-type, ordered Area Card, real task cleaning progress,
 * one primary REPORT A PROBLEM button, and collapsible prevention & doctor sections.
 */
public class BlockDetailsPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final BlockService blockService;
    private final TaskService taskService;
    private final MapPositionStore positionStore;
    private final Consumer<Block> onSearchSelected;
    private final Runnable onSetMyArea;
    private final Runnable onOpenReportForm;
    private final Runnable onOfficerUpdated;

    private User currentUser;
    private String myAreaBlockId;
    private Block selectedBlock;

    private boolean tipsExpanded = false;
    private boolean doctorExpanded = false;
    private String justExpandedTitle;
    private boolean updatingSearchText = false;

    private final SearchField searchField = new SearchField("Search your area...");
    private final JButton clearSearchBtn = new JButton("Clear");
    private final DefaultListModel<Block> suggestionsModel = new DefaultListModel<>();
    private final JList<Block> suggestionsList = new JList<>(suggestionsModel);
    private final JScrollPane suggestionsScroll = new JScrollPane(suggestionsList);
    private final JLabel noMatchLabel = new JLabel(" ");
    private final JPanel resultsContainer = new JPanel(new BorderLayout());
    private ArrayList<Block> currentMatches = new ArrayList<>();

    private final ScrollableBody bodyPanel = new ScrollableBody();
    private final JScrollPane scrollPane;

    public BlockDetailsPanel(BlockService blockService,
                             TaskService taskService,
                             Consumer<Block> onSearchSelected,
                             Runnable onSetMyArea,
                             Runnable onOpenReportForm) {
        this(blockService, taskService, new MapPositionStore(),
                onSearchSelected, onSetMyArea, onOpenReportForm);
    }

    public BlockDetailsPanel(BlockService blockService,
                             TaskService taskService,
                             MapPositionStore positionStore,
                             Consumer<Block> onSearchSelected,
                             Runnable onSetMyArea,
                             Runnable onOpenReportForm) {
        this(blockService, taskService, positionStore,
                onSearchSelected, onSetMyArea, onOpenReportForm, null);
    }

    public BlockDetailsPanel(BlockService blockService,
                             TaskService taskService,
                             MapPositionStore positionStore,
                             Consumer<Block> onSearchSelected,
                             Runnable onSetMyArea,
                             Runnable onOpenReportForm,
                             Runnable onOfficerUpdated) {
        this.blockService = blockService;
        this.taskService = taskService;
        this.positionStore = positionStore != null ? positionStore : new MapPositionStore();
        this.onSearchSelected = onSearchSelected;
        this.onSetMyArea = onSetMyArea;
        this.onOpenReportForm = onOpenReportForm;
        this.onOfficerUpdated = onOfficerUpdated;

        setPreferredSize(new Dimension(370, 560));
        setMinimumSize(new Dimension(330, 420));
        setLayout(new BorderLayout());
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UiStyle.BORDER_LIGHT));

        add(buildSearchBar(), BorderLayout.NORTH);

        bodyPanel.setLayout(new BoxLayout(bodyPanel, BoxLayout.Y_AXIS));
        bodyPanel.setBackground(Color.WHITE);
        bodyPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

        scrollPane = new JScrollPane(bodyPanel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        rebuildCard();
    }

    private JPanel buildSearchBar() {
        JPanel wrapper = new JPanel();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
        wrapper.setBackground(new Color(248, 250, 252));
        wrapper.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)));

        JPanel inputRow = new JPanel(new BorderLayout(6, 0));
        inputRow.setOpaque(false);
        inputRow.setAlignmentX(LEFT_ALIGNMENT);
        inputRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        searchField.setFont(UiStyle.BODY_FONT);
        searchField.setPreferredSize(new Dimension(260, 42));
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(185, 195, 208)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));

        UiStyle.styleSecondaryButton(clearSearchBtn, 42);
        clearSearchBtn.setPreferredSize(new Dimension(76, 42));
        clearSearchBtn.setMinimumSize(new Dimension(70, 42));
        clearSearchBtn.setToolTipText("Clear search text");
        clearSearchBtn.setVisible(false);
        clearSearchBtn.addActionListener(e -> {
            clearSearch();
            searchField.requestFocusInWindow();
        });

        inputRow.add(searchField, BorderLayout.CENTER);
        inputRow.add(clearSearchBtn, BorderLayout.EAST);

        // Inline live suggestion drawer (avoids macOS JPopupMenu stale-render bugs)
        suggestionsList.setFont(UiStyle.BODY_FONT);
        suggestionsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestionsList.setFixedCellHeight(34);
        suggestionsList.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        suggestionsList.setCellRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list,
                                                          Object value,
                                                          int index,
                                                          boolean isSelected,
                                                          boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Block block) {
                    Zone zone = blockService.findZoneForBlock(block);
                    String symbol = UiStyle.statusSymbol(block.getStatus(), UiStyle.BODY_FONT);
                    String text = symbol + "  " + block.getName()
                            + (zone != null ? " (" + zone.getName() + ")" : "");
                    setText(text);
                    setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
                    if (!isSelected) {
                        setBackground(Color.WHITE);
                        setForeground(UiStyle.TEXT_DARK);
                    }
                }
                return this;
            }
        });
        suggestionsList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int idx = suggestionsList.locationToIndex(e.getPoint());
                if (idx >= 0 && idx < suggestionsModel.getSize()) {
                    selectSearchMatch(suggestionsModel.getElementAt(idx));
                }
            }
        });

        suggestionsScroll.setBorder(BorderFactory.createLineBorder(new Color(185, 195, 208)));
        suggestionsScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        noMatchLabel.setFont(UiStyle.BODY_FONT);
        noMatchLabel.setForeground(UiStyle.STATUS_RED);
        noMatchLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(240, 190, 190)),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        noMatchLabel.setOpaque(true);
        noMatchLabel.setBackground(new Color(255, 245, 245));

        resultsContainer.setOpaque(false);
        resultsContainer.setAlignmentX(LEFT_ALIGNMENT);
        resultsContainer.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        resultsContainer.setVisible(false);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                onSearchChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                onSearchChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                onSearchChanged();
            }
        });

        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    clearSearch();
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN && suggestionsModel.getSize() > 0) {
                    int next = Math.min(suggestionsModel.getSize() - 1,
                            Math.max(0, suggestionsList.getSelectedIndex() + 1));
                    suggestionsList.setSelectedIndex(next);
                    suggestionsList.ensureIndexIsVisible(next);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP && suggestionsModel.getSize() > 0) {
                    int prev = Math.max(0, suggestionsList.getSelectedIndex() - 1);
                    suggestionsList.setSelectedIndex(prev);
                    suggestionsList.ensureIndexIsVisible(prev);
                    e.consume();
                }
            }
        });

        searchField.addActionListener(e -> {
            Block chosen = suggestionsList.getSelectedValue();
            if (chosen != null) {
                selectSearchMatch(chosen);
            } else if (!currentMatches.isEmpty()) {
                selectSearchMatch(currentMatches.get(0));
            }
        });

        wrapper.add(inputRow);
        wrapper.add(resultsContainer);
        return wrapper;
    }

    private void onSearchChanged() {
        if (updatingSearchText) {
            return;
        }
        String query = searchField.getText();
        clearSearchBtn.setVisible(query != null && !query.isEmpty());
        resultsContainer.removeAll();
        suggestionsModel.clear();
        currentMatches.clear();

        if (query == null || query.isBlank()) {
            resultsContainer.setVisible(false);
            revalidate();
            repaint();
            return;
        }

        currentMatches = blockService.searchBlocks(query);
        if (currentMatches.isEmpty()) {
            noMatchLabel.setText("No Dhaka area matched \"" + query.trim() + "\"");
            resultsContainer.add(noMatchLabel, BorderLayout.CENTER);
        } else {
            for (Block block : currentMatches) {
                suggestionsModel.addElement(block);
            }
            int visibleRows = Math.min(currentMatches.size(), 6);
            suggestionsList.setVisibleRowCount(visibleRows);
            suggestionsScroll.setPreferredSize(new Dimension(320, visibleRows * 34 + 4));
            suggestionsList.setSelectedIndex(0);
            suggestionsList.ensureIndexIsVisible(0);
            resultsContainer.add(suggestionsScroll, BorderLayout.CENTER);
        }

        resultsContainer.setVisible(true);
        revalidate();
        repaint();
    }

    private void clearSearch() {
        updatingSearchText = true;
        searchField.setText("");
        updatingSearchText = false;
        clearSearchBtn.setVisible(false);
        resultsContainer.removeAll();
        resultsContainer.setVisible(false);
        suggestionsModel.clear();
        currentMatches.clear();
        revalidate();
        repaint();
    }

    private void selectSearchMatch(Block block) {
        clearSearch();
        if (onSearchSelected != null) {
            onSearchSelected.accept(block);
        }
    }

    public void setContext(User user, String myAreaBlockId, Block selectedBlock) {
        if (user == null && myAreaBlockId == null && selectedBlock == null) {
            clearSearch();
        }
        boolean areaChanged = (this.selectedBlock == null && selectedBlock != null)
                || (this.selectedBlock != null && selectedBlock != null
                && !this.selectedBlock.getId().equals(selectedBlock.getId()));

        this.currentUser = user;
        this.myAreaBlockId = myAreaBlockId;
        this.selectedBlock = selectedBlock;
        if (areaChanged) {
            this.tipsExpanded = false;
            this.doctorExpanded = false;
        }
        rebuildCard();
        if (areaChanged) {
            scrollToTop();
        }
    }

    public Block getSelectedBlock() {
        return selectedBlock;
    }

    public void refreshView() {
        rebuildCard();
    }

    private void scrollToTop() {
        SwingUtilities.invokeLater(() -> {
            scrollPane.getViewport().setViewPosition(new java.awt.Point(0, 0));
            scrollPane.getVerticalScrollBar().setValue(0);
        });
    }

    private void rebuildCard() {
        bodyPanel.removeAll();

        if (selectedBlock == null) {
            JTextArea prompt = UiStyle.makeWrappedText(
                    "Search your area above or click any circle on the map to see its dengue risk and cleaning status.",
                    UiStyle.BODY_FONT, UiStyle.TEXT_MUTED);
            prompt.setAlignmentX(LEFT_ALIGNMENT);
            bodyPanel.add(prompt);
            bodyPanel.add(Box.createVerticalStrut(14));
            addHighRiskNearbySection();
            bodyPanel.revalidate();
            bodyPanel.repaint();
            return;
        }

        // 1. Area name (+ My area badge or Set as my area)
        JPanel titleRow = new JPanel(new BorderLayout(8, 0));
        titleRow.setOpaque(false);
        titleRow.setAlignmentX(LEFT_ALIGNMENT);
        titleRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        JLabel areaLabel = new JLabel(selectedBlock.getName());
        areaLabel.setFont(new Font("SansSerif", Font.BOLD, 22));
        areaLabel.setForeground(UiStyle.TEXT_DARK);
        titleRow.add(areaLabel, BorderLayout.WEST);

        boolean isMyArea = selectedBlock.getId().equals(myAreaBlockId);
        if (isMyArea) {
            JLabel myTag = new JLabel("My area");
            myTag.setFont(UiStyle.BODY_BOLD);
            myTag.setForeground(UiStyle.BRAND_NAVY);
            myTag.setOpaque(true);
            myTag.setBackground(new Color(224, 240, 255));
            myTag.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
            JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
            rightWrap.setOpaque(false);
            rightWrap.add(myTag);
            titleRow.add(rightWrap, BorderLayout.EAST);
        }
        bodyPanel.add(titleRow);

        Zone zone = blockService.findZoneForBlock(selectedBlock);
        if (zone != null) {
            JLabel zoneLabel = new JLabel(zone.getName() + ", Dhaka");
            zoneLabel.setFont(UiStyle.BODY_FONT);
            zoneLabel.setForeground(UiStyle.TEXT_MUTED);
            zoneLabel.setAlignmentX(LEFT_ALIGNMENT);
            bodyPanel.add(zoneLabel);
        }
        if (!isMyArea && (currentUser instanceof Resident || currentUser == null)) {
            bodyPanel.add(Box.createVerticalStrut(6));
            JButton setBtn = new JButton("Set as my area");
            UiStyle.styleSecondaryButton(setBtn, 40);
            setBtn.setAlignmentX(LEFT_ALIGNMENT);
            setBtn.addActionListener(e -> {
                if (onSetMyArea != null) {
                    onSetMyArea.run();
                }
            });
            bodyPanel.add(setBtn);
        }
        bodyPanel.add(Box.createVerticalStrut(12));

        // 2. Status in large text (>= 22pt) with symbol and colour
        BlockStatus status = selectedBlock.getStatus();
        int verifiedRecent = blockService.countRecentVerifiedCases(selectedBlock)
                + blockService.countRecentVerifiedBreedingSites(selectedBlock);
        String symbol = UiStyle.statusSymbol(status, UiStyle.STATUS_FONT);
        String headline = status == BlockStatus.GREEN
                ? UiStyle.greenStatusLabel(verifiedRecent)
                : UiStyle.statusHeadline(status);
        JLabel statusLabel = new JLabel(
                "<html><div style='text-align:center'>" + symbol + "  " + headline + "</div></html>",
                SwingConstants.CENTER);
        statusLabel.setOpaque(true);
        statusLabel.setFont(UiStyle.STATUS_FONT);
        statusLabel.setBackground(UiStyle.statusColor(status));
        statusLabel.setForeground(UiStyle.statusTextColor(status));
        statusLabel.setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 8));
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        statusLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, headline.length() > 18 ? 72 : 52));
        bodyPanel.add(statusLabel);
        bodyPanel.add(Box.createVerticalStrut(12));

        // 3. One action sentence
        JTextArea actionText = UiStyle.makeWrappedText(
                getActionSentence(status), UiStyle.BODY_BOLD, UiStyle.TEXT_DARK);
        actionText.setAlignmentX(LEFT_ALIGNMENT);
        bodyPanel.add(actionText);
        bodyPanel.add(Box.createVerticalStrut(10));

        // 3b. Custom City Corporation Zone Notice (visible to all roles when present)
        if (zone != null && zone.hasOfficerMessage()) {
            addZoneNoticeBox(zone);
        }

        // 4. Cleaning progress from real task data (hidden when area needs no cleaning)
        String cleaningText = buildRealCleaningProgress(selectedBlock);
        if (cleaningText != null) {
            JPanel cleanBox = new JPanel(new BorderLayout());
            cleanBox.setBackground(new Color(248, 250, 252));
            cleanBox.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT),
                    BorderFactory.createEmptyBorder(8, 10, 8, 10)));
            cleanBox.setAlignmentX(LEFT_ALIGNMENT);
            cleanBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));

            JTextArea cleanArea = UiStyle.makeWrappedText(
                    cleaningText, UiStyle.BODY_FONT, UiStyle.TEXT_DARK);
            cleanBox.add(cleanArea, BorderLayout.CENTER);
            cleanBox.setMaximumSize(new Dimension(Integer.MAX_VALUE,
                    cleanArea.getPreferredSize().height + 24));
            bodyPanel.add(cleanBox);
            bodyPanel.add(Box.createVerticalStrut(10));
        }

        // 5. Case and breeding-site counts in one small line
        JTextArea countsLine = UiStyle.makeWrappedText(
                buildCountsLine(selectedBlock), UiStyle.BODY_FONT, UiStyle.TEXT_MUTED);
        countsLine.setAlignmentX(LEFT_ALIGNMENT);
        bodyPanel.add(countsLine);
        bodyPanel.add(Box.createVerticalStrut(10));

        // 6. Primary action or inline Officer controls
        if (currentUser instanceof Resident || currentUser == null) {
            JButton reportBtn = new JButton("REPORT A PROBLEM");
            UiStyle.stylePrimaryButton(reportBtn, 46);
            reportBtn.setAlignmentX(LEFT_ALIGNMENT);
            reportBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
            reportBtn.addActionListener(e -> {
                if (onOpenReportForm != null) {
                    onOpenReportForm.run();
                }
            });
            bodyPanel.add(reportBtn);
            bodyPanel.add(Box.createVerticalStrut(12));
        } else if (currentUser instanceof Officer officer) {
            addOfficerControlsSection(officer, selectedBlock, zone);
            bodyPanel.add(Box.createVerticalStrut(10));
        }

        // 7. Collapsed Prevention tips & When to see a doctor sections
        addAccordionSection(
                "Prevention tips",
                tipsExpanded,
                "1. Empty and scrub flower pots, AC trays, and buckets twice a week.\n"
                + "2. Cover stored water drums and rooftop tanks tightly.\n"
                + "3. Sleep under mosquito nets and use repellent during the day.",
                () -> {
                    tipsExpanded = !tipsExpanded;
                    justExpandedTitle = tipsExpanded ? "Prevention tips" : null;
                    rebuildCard();
                });

        bodyPanel.add(Box.createVerticalStrut(6));

        addAccordionSection(
                "When to see a doctor",
                doctorExpanded,
                "Visit a clinic or doctor right away if someone has high fever for more than 2 days, "
                + "severe stomach pain, repeated vomiting, bleeding from the nose or gums, or unusual weakness.",
                () -> {
                    doctorExpanded = !doctorExpanded;
                    justExpandedTitle = doctorExpanded ? "When to see a doctor" : null;
                    rebuildCard();
                });

        bodyPanel.add(Box.createVerticalStrut(14));
        addHighRiskNearbySection();

        bodyPanel.add(Box.createVerticalGlue());
        bodyPanel.revalidate();
        bodyPanel.repaint();
    }

    private void addHighRiskNearbySection() {
        JPanel divider = new JPanel();
        divider.setBackground(UiStyle.BORDER_LIGHT);
        divider.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        divider.setPreferredSize(new Dimension(320, 1));
        divider.setAlignmentX(LEFT_ALIGNMENT);
        bodyPanel.add(divider);
        bodyPanel.add(Box.createVerticalStrut(12));

        JLabel header = new JLabel("High-risk areas now");
        header.setFont(UiStyle.BODY_BOLD);
        header.setForeground(UiStyle.TEXT_DARK);
        header.setAlignmentX(LEFT_ALIGNMENT);
        bodyPanel.add(header);
        bodyPanel.add(Box.createVerticalStrut(8));

        ArrayList<Block> highRisk = new ArrayList<>(blockService.getHighRiskBlocks());
        if (highRisk.isEmpty()) {
            JTextArea noneText = UiStyle.makeWrappedText(
                    "No high-risk areas in Dhaka right now.", UiStyle.BODY_FONT, UiStyle.TEXT_MUTED);
            noneText.setAlignmentX(LEFT_ALIGNMENT);
            bodyPanel.add(noneText);
            return;
        }

        double[] origin = selectedBlock != null
                ? positionStore.getBlockCoordinates(selectedBlock.getName())
                : positionStore.getDhakaCoordinates();

        highRisk.sort((a, b) -> {
            double da = distanceKm(origin, positionStore.getBlockCoordinates(a.getName()));
            double db = distanceKm(origin, positionStore.getBlockCoordinates(b.getName()));
            int cmp = Double.compare(da, db);
            return cmp != 0 ? cmp : a.getName().compareToIgnoreCase(b.getName());
        });

        int limit = Math.min(5, highRisk.size());
        for (int i = 0; i < limit; i++) {
            Block block = highRisk.get(i);
            double distKm = distanceKm(origin, positionStore.getBlockCoordinates(block.getName()));
            String distText = String.format(Locale.US, "%.1f km", distKm);

            JButton itemBtn = new JButton();
            itemBtn.setLayout(new BorderLayout(8, 0));
            itemBtn.setBackground(new Color(254, 242, 242));
            itemBtn.setOpaque(true);
            itemBtn.setFocusPainted(false);
            itemBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            itemBtn.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(248, 198, 198)),
                    BorderFactory.createEmptyBorder(6, 10, 6, 10)));
            itemBtn.setAlignmentX(LEFT_ALIGNMENT);
            itemBtn.setPreferredSize(new Dimension(320, 42));
            itemBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            itemBtn.setToolTipText("Jump to " + block.getName() + " (" + distText + ")");

            JLabel nameLbl = new JLabel("!  " + block.getName());
            nameLbl.setFont(UiStyle.BODY_BOLD);
            nameLbl.setForeground(new Color(153, 27, 27));

            JLabel distLbl = new JLabel(distText);
            distLbl.setFont(UiStyle.BODY_FONT);
            distLbl.setForeground(UiStyle.TEXT_MUTED);

            itemBtn.add(nameLbl, BorderLayout.WEST);
            itemBtn.add(distLbl, BorderLayout.EAST);
            itemBtn.addActionListener(e -> selectSearchMatch(block));

            bodyPanel.add(itemBtn);
            if (i < limit - 1) {
                bodyPanel.add(Box.createVerticalStrut(6));
            }
        }
    }

    private double distanceKm(double[] coordA, double[] coordB) {
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(coordB[0] - coordA[0]);
        double dLon = Math.toRadians(coordB[1] - coordA[1]);
        double lat1 = Math.toRadians(coordA[0]);
        double lat2 = Math.toRadians(coordB[0]);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }

    private void addAccordionSection(String title,
                                     boolean expanded,
                                     String content,
                                     Runnable onToggle) {
        JButton toggle = new JButton((expanded ? "▾  " : "▸  ") + title);
        toggle.setFont(UiStyle.BODY_BOLD);
        toggle.setForeground(UiStyle.TEXT_DARK);
        toggle.setHorizontalAlignment(SwingConstants.LEFT);
        toggle.setBackground(new Color(246, 248, 250));
        toggle.setOpaque(true);
        toggle.setFocusPainted(false);
        toggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        toggle.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        toggle.setAlignmentX(LEFT_ALIGNMENT);
        toggle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        toggle.setPreferredSize(new Dimension(320, 42));
        toggle.addActionListener(e -> onToggle.run());

        bodyPanel.add(toggle);

        if (expanded) {
            JPanel contentWrap = new JPanel(new BorderLayout());
            contentWrap.setBackground(Color.WHITE);
            contentWrap.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 1, 1, 1, UiStyle.BORDER_LIGHT),
                    BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            contentWrap.setAlignmentX(LEFT_ALIGNMENT);

            JTextArea body = UiStyle.makeWrappedText(content, UiStyle.BODY_FONT, UiStyle.TEXT_DARK);
            contentWrap.add(body, BorderLayout.CENTER);
            contentWrap.setMaximumSize(new Dimension(Integer.MAX_VALUE,
                    body.getPreferredSize().height + 26));
            bodyPanel.add(contentWrap);
            if (title.equals(justExpandedTitle)) {
                justExpandedTitle = null;
                SwingUtilities.invokeLater(() -> bodyPanel.scrollRectToVisible(contentWrap.getBounds()));
            }
        }
    }

    private String getActionSentence(BlockStatus status) {
        return switch (status) {
            case RED -> "Protect yourself from mosquito bites and remove standing water around your home.";
            case YELLOW -> "Keep drains and water containers covered so mosquitoes do not return.";
            case GREEN -> "Empty and scrub flower pots, AC trays, and buckets twice a week.";
        };
    }

    private void addZoneNoticeBox(Zone zone) {
        JPanel noticeBox = new JPanel();
        noticeBox.setLayout(new BoxLayout(noticeBox, BoxLayout.Y_AXIS));
        noticeBox.setBackground(new Color(239, 246, 255));
        noticeBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(147, 197, 253)),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        noticeBox.setAlignmentX(LEFT_ALIGNMENT);

        JLabel titleLbl = new JLabel("City Corporation Notice (" + zone.getName() + ")");
        titleLbl.setFont(UiStyle.BODY_BOLD);
        titleLbl.setForeground(new Color(30, 64, 175));
        titleLbl.setAlignmentX(LEFT_ALIGNMENT);

        JTextArea msgArea = UiStyle.makeWrappedText(
                zone.getOfficerMessage(), UiStyle.BODY_FONT, UiStyle.TEXT_DARK);
        msgArea.setAlignmentX(LEFT_ALIGNMENT);

        noticeBox.add(titleLbl);
        noticeBox.add(Box.createVerticalStrut(4));
        noticeBox.add(msgArea);
        if (zone.getOfficerMessageAt() != null) {
            JLabel timeLbl = new JLabel("Sent " + AppClock.formatDateTime(zone.getOfficerMessageAt()));
            timeLbl.setFont(new Font("SansSerif", Font.PLAIN, 12));
            timeLbl.setForeground(UiStyle.TEXT_MUTED);
            timeLbl.setAlignmentX(LEFT_ALIGNMENT);
            noticeBox.add(Box.createVerticalStrut(4));
            noticeBox.add(timeLbl);
        }
        noticeBox.setMaximumSize(new Dimension(Integer.MAX_VALUE,
                msgArea.getPreferredSize().height + 64));
        bodyPanel.add(noticeBox);
        bodyPanel.add(Box.createVerticalStrut(10));
    }

    private void addOfficerControlsSection(Officer officer, Block block, Zone zone) {
        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBackground(new Color(248, 250, 252));
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 196, 214)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        box.setAlignmentX(LEFT_ALIGNMENT);

        JLabel heading = new JLabel("Officer Controls");
        heading.setFont(UiStyle.BODY_BOLD);
        heading.setForeground(UiStyle.BRAND_NAVY);
        heading.setAlignmentX(LEFT_ALIGNMENT);
        box.add(heading);
        box.add(Box.createVerticalStrut(6));

        JLabel areaColorLbl = new JLabel("Set " + block.getName() + " color:");
        areaColorLbl.setFont(UiStyle.BODY_FONT);
        areaColorLbl.setForeground(UiStyle.TEXT_DARK);
        areaColorLbl.setAlignmentX(LEFT_ALIGNMENT);
        box.add(areaColorLbl);
        box.add(Box.createVerticalStrut(4));

        JPanel areaBtnRow = new JPanel(new GridLayout(1, 3, 6, 0));
        areaBtnRow.setOpaque(false);
        areaBtnRow.setAlignmentX(LEFT_ALIGNMENT);
        areaBtnRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        areaBtnRow.add(makeStatusActionButton("Red", BlockStatus.RED, block.getStatus() == BlockStatus.RED, () -> {
            blockService.setBlockStatus(officer, block.getId(), BlockStatus.RED);
            afterOfficerMapEdit();
        }));
        areaBtnRow.add(makeStatusActionButton("Yellow", BlockStatus.YELLOW, block.getStatus() == BlockStatus.YELLOW, () -> {
            blockService.setBlockStatus(officer, block.getId(), BlockStatus.YELLOW);
            afterOfficerMapEdit();
        }));
        areaBtnRow.add(makeStatusActionButton("Green", BlockStatus.GREEN, block.getStatus() == BlockStatus.GREEN, () -> {
            blockService.setBlockStatus(officer, block.getId(), BlockStatus.GREEN);
            afterOfficerMapEdit();
        }));
        box.add(areaBtnRow);
        box.add(Box.createVerticalStrut(8));

        if (zone != null) {
            JLabel zoneColorLbl = new JLabel("Set whole " + zone.getName() + " zone color:");
            zoneColorLbl.setFont(UiStyle.BODY_FONT);
            zoneColorLbl.setForeground(UiStyle.TEXT_DARK);
            zoneColorLbl.setAlignmentX(LEFT_ALIGNMENT);
            box.add(zoneColorLbl);
            box.add(Box.createVerticalStrut(4));

            JPanel zoneBtnRow = new JPanel(new GridLayout(1, 3, 6, 0));
            zoneBtnRow.setOpaque(false);
            zoneBtnRow.setAlignmentX(LEFT_ALIGNMENT);
            zoneBtnRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            zoneBtnRow.add(makeStatusActionButton("Zone Red", BlockStatus.RED, false, () -> {
                blockService.setZoneStatus(officer, zone.getName(), BlockStatus.RED);
                afterOfficerMapEdit();
            }));
            zoneBtnRow.add(makeStatusActionButton("Zone Yellow", BlockStatus.YELLOW, false, () -> {
                blockService.setZoneStatus(officer, zone.getName(), BlockStatus.YELLOW);
                afterOfficerMapEdit();
            }));
            zoneBtnRow.add(makeStatusActionButton("Zone Green", BlockStatus.GREEN, false, () -> {
                blockService.setZoneStatus(officer, zone.getName(), BlockStatus.GREEN);
                afterOfficerMapEdit();
            }));
            box.add(zoneBtnRow);
            box.add(Box.createVerticalStrut(10));

            JLabel msgLbl = new JLabel("Send custom message to " + zone.getName() + ":");
            msgLbl.setFont(UiStyle.BODY_FONT);
            msgLbl.setForeground(UiStyle.TEXT_DARK);
            msgLbl.setAlignmentX(LEFT_ALIGNMENT);
            box.add(msgLbl);
            box.add(Box.createVerticalStrut(4));

            JTextField msgField = new JTextField(zone.getOfficerMessage());
            msgField.setFont(UiStyle.BODY_FONT);
            msgField.setAlignmentX(LEFT_ALIGNMENT);
            msgField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            box.add(msgField);
            box.add(Box.createVerticalStrut(6));

            JPanel msgBtnRow = new JPanel(new GridLayout(1, 2, 6, 0));
            msgBtnRow.setOpaque(false);
            msgBtnRow.setAlignmentX(LEFT_ALIGNMENT);
            msgBtnRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

            JButton sendBtn = new JButton("Send Notice");
            UiStyle.stylePrimaryButton(sendBtn, 36);
            sendBtn.addActionListener(e -> {
                String text = msgField.getText();
                if (text == null || text.isBlank()) {
                    javax.swing.JOptionPane.showMessageDialog(
                            this, "Please type a custom message first.",
                            "Zone Notice", javax.swing.JOptionPane.WARNING_MESSAGE);
                    return;
                }
                blockService.sendZoneMessage(officer, zone.getName(), text);
                afterOfficerMapEdit();
            });

            JButton clearBtn = new JButton("Clear Notice");
            UiStyle.styleSecondaryButton(clearBtn, 36);
            clearBtn.setEnabled(zone.hasOfficerMessage());
            clearBtn.addActionListener(e -> {
                blockService.clearZoneMessage(officer, zone.getName());
                afterOfficerMapEdit();
            });

            msgBtnRow.add(sendBtn);
            msgBtnRow.add(clearBtn);
            box.add(msgBtnRow);
        }

        box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height + 16));
        bodyPanel.add(box);
    }

    private JButton makeStatusActionButton(String text,
                                           BlockStatus status,
                                           boolean active,
                                           Runnable onClick) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setOpaque(true);
        btn.setBackground(UiStyle.statusColor(status));
        btn.setForeground(UiStyle.statusTextColor(status));
        btn.setBorder(active
                ? BorderFactory.createLineBorder(new Color(15, 23, 42), 2)
                : BorderFactory.createEmptyBorder(6, 6, 6, 6));
        btn.addActionListener(e -> onClick.run());
        return btn;
    }

    private void afterOfficerMapEdit() {
        rebuildCard();
        if (onOfficerUpdated != null) {
            onOfficerUpdated.run();
        }
    }

    private String buildRealCleaningProgress(Block block) {
        CleaningTask openTask = taskService.findOpenTaskForBlock(block.getId());
        if (openTask != null) {
            if (openTask.getState() == TaskState.ASSIGNED) {
                return "Cleaning: Cleaner assigned.";
            }
            if (openTask.getState() == TaskState.DONE) {
                return "Cleaning: Cleaned, waiting for approval.";
            }
        }
        BlockStatus status = block.getStatus();
        if (status == BlockStatus.RED) {
            return "Cleaning: Waiting for a cleaner.";
        }
        if (status == BlockStatus.YELLOW) {
            return "Cleaning: Stay careful.";
        }
        return null;
    }

    private String buildCountsLine(Block block) {
        int cases = blockService.countRecentVerifiedCases(block);
        int breeding = blockService.countRecentVerifiedBreedingSites(block);
        if (cases == 0 && breeding == 0) {
            return "No recent dengue cases or breeding sites reported.";
        }
        String caseWord = cases == 1 ? "dengue case" : "dengue cases";
        String siteWord = breeding == 1 ? "breeding site" : "breeding sites";
        return cases + " " + caseWord + " and " + breeding + " " + siteWord + " reported recently.";
    }

    private static final class SearchField extends JTextField {
        private static final long serialVersionUID = 1L;
        private final String placeholder;

        SearchField(String placeholder) {
            this.placeholder = placeholder;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && !isFocusOwner()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(getFont());
                g2.setColor(new Color(130, 140, 154));
                int y = (getHeight() + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2;
                g2.drawString(placeholder, getInsets().left + 2, y);
                g2.dispose();
            }
        }
    }

    private static final class ScrollableBody extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 48;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
