package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.Zone;
import com.denguewatch.service.BlockService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Calm onboarding screen shown once on a new resident's first login
 * and at the start of a guest session: "Which area do you live in?"
 */
public class AreaPickerPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final BlockService blockService;
    private final Consumer<Block> onAreaConfirmed;
    private final Runnable onBackToLogin;

    private final JTextField searchField = new JTextField();
    private final DefaultListModel<Block> listModel = new DefaultListModel<>();
    private final JList<Block> areaList = new JList<>(listModel);
    private final JLabel statusMsgLabel = new JLabel(" ");
    private final JButton continueButton = new JButton("Continue to map");

    public AreaPickerPanel(BlockService blockService,
                           Consumer<Block> onAreaConfirmed,
                           Runnable onBackToLogin) {
        this.blockService = blockService;
        this.onAreaConfirmed = onAreaConfirmed;
        this.onBackToLogin = onBackToLogin;

        setLayout(new GridBagLayout());
        setBackground(UiStyle.PAGE_BG);
        buildUi();
    }

    private void buildUi() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(26, 30, 26, 30)));
        card.setPreferredSize(new Dimension(520, 500));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 0, 4, 0);

        JLabel title = new JLabel("Which area do you live in?");
        title.setFont(new Font("SansSerif", Font.BOLD, 24));
        title.setForeground(UiStyle.BRAND_NAVY);
        gbc.gridy = 0;
        card.add(title, gbc);

        JLabel subtitle = new JLabel("Choose your Dhaka neighborhood to check risk and cleaning updates.");
        subtitle.setFont(UiStyle.BODY_FONT);
        subtitle.setForeground(UiStyle.TEXT_MUTED);
        gbc.gridy = 1;
        gbc.insets = new Insets(2, 0, 12, 0);
        card.add(subtitle, gbc);

        searchField.setFont(UiStyle.BODY_FONT);
        searchField.setPreferredSize(new Dimension(420, 42));
        searchField.setToolTipText("Type an area name such as Mirpur-10, Banani, or Dhanmondi");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 192, 206)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterAreas();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filterAreas();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filterAreas();
            }
        });
        gbc.gridy = 2;
        gbc.insets = new Insets(4, 0, 8, 0);
        card.add(searchField, gbc);

        areaList.setFont(UiStyle.BODY_FONT);
        areaList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        areaList.setFixedCellHeight(34);
        areaList.setCellRenderer(new DefaultListCellRenderer() {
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
                    String text = zone != null
                            ? block.getName() + "  (" + zone.getName() + ")"
                            : block.getName();
                    setText(text);
                    setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
                }
                return this;
            }
        });
        areaList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                continueButton.setEnabled(areaList.getSelectedValue() != null);
            }
        });
        areaList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && areaList.getSelectedValue() != null) {
                    confirmSelection();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(areaList);
        scroll.setPreferredSize(new Dimension(420, 230));
        gbc.gridy = 3;
        gbc.weighty = 1.0;
        gbc.fill = GridBagConstraints.BOTH;
        card.add(scroll, gbc);

        statusMsgLabel.setFont(UiStyle.BODY_FONT);
        statusMsgLabel.setForeground(new Color(185, 28, 28));
        gbc.gridy = 4;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        card.add(statusMsgLabel, gbc);

        UiStyle.stylePrimaryButton(continueButton, 44);
        continueButton.addActionListener(e -> confirmSelection());
        gbc.gridy = 5;
        gbc.insets = new Insets(6, 0, 6, 0);
        card.add(continueButton, gbc);

        JButton backBtn = new JButton("Back to log in");
        UiStyle.styleSecondaryButton(backBtn, 40);
        backBtn.addActionListener(e -> {
            if (onBackToLogin != null) {
                onBackToLogin.run();
            }
        });
        gbc.gridy = 6;
        gbc.insets = new Insets(2, 0, 0, 0);
        card.add(backBtn, gbc);

        add(card);
    }

    public void reset() {
        searchField.setText("");
        statusMsgLabel.setText(" ");
        filterAreas();
        if (listModel.getSize() > 0) {
            areaList.setSelectedIndex(0);
        }
    }

    private void filterAreas() {
        String query = searchField.getText();
        ArrayList<Block> matches = (query == null || query.isBlank())
                ? blockService.getAllBlocks()
                : blockService.searchBlocks(query);

        listModel.clear();
        for (Block block : matches) {
            listModel.addElement(block);
        }

        if (matches.isEmpty()) {
            statusMsgLabel.setText("No Dhaka area matched \"" + query.trim() + "\".");
            continueButton.setEnabled(false);
        } else {
            statusMsgLabel.setText(" ");
            areaList.setSelectedIndex(0);
            continueButton.setEnabled(true);
        }
    }

    private void confirmSelection() {
        Block chosen = areaList.getSelectedValue();
        if (chosen == null) {
            statusMsgLabel.setText("Please pick an area from the list.");
            return;
        }
        if (onAreaConfirmed != null) {
            onAreaConfirmed.accept(chosen);
        }
    }
}
