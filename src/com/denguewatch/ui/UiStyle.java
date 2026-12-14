package com.denguewatch.ui;

import com.denguewatch.model.BlockStatus;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JTextArea;

/**
 * Shared visual constants and plain-language helpers for resident and guest UI screens.
 */
final class UiStyle {

    static final Color BRAND_NAVY = new Color(22, 62, 102);
    static final Color PAGE_BG = new Color(245, 248, 251);
    static final Color TEXT_DARK = new Color(24, 34, 48);
    static final Color TEXT_MUTED = new Color(85, 96, 110);
    static final Color BORDER_LIGHT = new Color(214, 222, 230);

    static final Color STATUS_RED = new Color(211, 47, 47);
    static final Color STATUS_YELLOW = new Color(245, 184, 20);
    static final Color STATUS_GREEN = new Color(36, 148, 69);

    static final Font BODY_FONT = new Font("SansSerif", Font.PLAIN, 14);
    static final Font BODY_BOLD = new Font("SansSerif", Font.BOLD, 14);
    static final Font STATUS_FONT = new Font("SansSerif", Font.BOLD, 22);
    static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 22);

    private UiStyle() {
    }

    static void stylePrimaryButton(JButton button, int height) {
        button.setFont(new Font("SansSerif", Font.BOLD, 15));
        button.setBackground(BRAND_NAVY);
        button.setForeground(Color.WHITE);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        Dimension pref = button.getPreferredSize();
        button.setPreferredSize(new Dimension(Math.max(160, pref.width), Math.max(40, height)));
        button.setMinimumSize(new Dimension(120, Math.max(40, height)));
    }

    static void styleSecondaryButton(JButton button, int height) {
        button.setFont(BODY_FONT);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Dimension pref = button.getPreferredSize();
        button.setPreferredSize(new Dimension(Math.max(100, pref.width + 12), Math.max(40, height)));
        button.setMinimumSize(new Dimension(80, Math.max(40, height)));
    }

    static JTextArea makeWrappedText(String text, Font font, Color color) {
        JTextArea area = new JTextArea(text) {
            private static final long serialVersionUID = 1L;

            @Override
            public Dimension getMaximumSize() {
                Dimension pref = getPreferredSize();
                return new Dimension(Integer.MAX_VALUE, pref.height);
            }
        };
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(font);
        area.setForeground(color);
        area.setBorder(null);
        area.setSize(new Dimension(320, Short.MAX_VALUE));
        return area;
    }

    static String checkSymbol(Font font) {
        return (font != null && font.canDisplay('\u2713')) ? "\u2713" : "OK";
    }

    static String starSymbol(Font font) {
        return (font != null && font.canDisplay('\u2605')) ? "\u2605" : "*";
    }

    static String statusSymbol(BlockStatus status, Font font) {
        return switch (status) {
            case RED -> "!";
            case YELLOW -> "~";
            case GREEN -> checkSymbol(font);
        };
    }

    static String statusHeadline(BlockStatus status) {
        return switch (status) {
            case RED -> "HIGH RISK";
            case YELLOW -> "STAY CAREFUL";
            case GREEN -> "NO MAJOR REPORTS";
        };
    }

    static String greenStatusLabel(int verifiedRecentCount) {
        return verifiedRecentCount > 0 ? "A few reports, stay alert" : "No major reports";
    }

    static String statusLabelForCounts(BlockStatus status, int verifiedRecentCount) {
        return switch (status) {
            case RED -> "High risk";
            case YELLOW -> "Stay careful";
            case GREEN -> greenStatusLabel(verifiedRecentCount);
        };
    }

    static Color statusColor(BlockStatus status) {
        return switch (status) {
            case RED -> STATUS_RED;
            case YELLOW -> STATUS_YELLOW;
            case GREEN -> STATUS_GREEN;
        };
    }

    static Color statusTextColor(BlockStatus status) {
        return status == BlockStatus.YELLOW ? new Color(45, 35, 5) : Color.WHITE;
    }
}
