package com.denguewatch.ui;

import com.denguewatch.model.Resident;
import com.denguewatch.service.AuthService;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * Resident registration screen.
 */
public class RegisterPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final AuthService authService;
    private final MainFrame mainFrame;

    private final JTextField nameField = new JTextField(18);
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JPasswordField confirmPasswordField = new JPasswordField(18);
    private final JTextField phoneField = new JTextField(18);
    private final JTextField addressField = new JTextField(18);
    private final JLabel errorLabel = new JLabel(" ");

    public RegisterPanel(AuthService authService, MainFrame mainFrame) {
        this.authService = authService;
        this.mainFrame = mainFrame;

        setLayout(new GridBagLayout());
        setBackground(UiStyle.PAGE_BG);
        buildUi();
    }

    private void buildUi() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(24, 32, 24, 32)));
        card.setPreferredSize(new Dimension(500, 540));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridwidth = 2;

        JLabel heading = new JLabel("Create resident account");
        heading.setFont(new Font("SansSerif", Font.BOLD, 22));
        heading.setForeground(UiStyle.BRAND_NAVY);
        gbc.gridy = 0;
        card.add(heading, gbc);

        JLabel privacy = new JLabel("Your name, phone, and address are never shown to other residents.");
        privacy.setFont(new Font("SansSerif", Font.PLAIN, 13));
        privacy.setForeground(UiStyle.TEXT_MUTED);
        gbc.gridy = 1;
        card.add(privacy, gbc);

        gbc.gridwidth = 1;
        addFieldRow(card, gbc, 2, "Full name", nameField);
        addFieldRow(card, gbc, 3, "Username", usernameField);
        addFieldRow(card, gbc, 4, "Password (4+ chars)", passwordField);
        addFieldRow(card, gbc, 5, "Confirm password", confirmPasswordField);
        addFieldRow(card, gbc, 6, "Phone", phoneField);
        addFieldRow(card, gbc, 7, "Dhaka address", addressField);

        errorLabel.setForeground(UiStyle.STATUS_RED);
        errorLabel.setFont(UiStyle.BODY_FONT);
        gbc.gridy = 8;
        gbc.gridx = 0;
        gbc.gridwidth = 2;
        card.add(errorLabel, gbc);

        JButton submitBtn = new JButton("Create account");
        UiStyle.stylePrimaryButton(submitBtn, 44);
        submitBtn.addActionListener(e -> handleRegister());
        gbc.gridy = 9;
        card.add(submitBtn, gbc);

        JButton backBtn = new JButton("Back to log in");
        UiStyle.styleSecondaryButton(backBtn, 40);
        backBtn.addActionListener(e -> {
            clearForm();
            mainFrame.showLoginScreen();
        });
        gbc.gridy = 10;
        card.add(backBtn, gbc);

        add(card);
    }

    private void addFieldRow(JPanel card, GridBagConstraints gbc, int row, String labelText, JTextField field) {
        JLabel label = new JLabel(labelText);
        label.setFont(UiStyle.BODY_BOLD);
        field.setFont(UiStyle.BODY_FONT);
        field.setPreferredSize(new Dimension(210, 38));

        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.4;
        card.add(label, gbc);
        gbc.gridx = 1;
        gbc.weightx = 0.6;
        card.add(field, gbc);
    }

    private void handleRegister() {
        String password = new String(passwordField.getPassword());
        String confirm = new String(confirmPasswordField.getPassword());
        if (!password.equals(confirm)) {
            errorLabel.setText("Passwords do not match.");
            return;
        }

        try {
            Resident resident = authService.registerResident(
                    nameField.getText(),
                    usernameField.getText(),
                    password,
                    phoneField.getText(),
                    addressField.getText());
            clearForm();
            mainFrame.onUserAuthenticated(resident);
        } catch (IllegalArgumentException ex) {
            errorLabel.setText(ex.getMessage());
        }
    }

    public void clearForm() {
        nameField.setText("");
        usernameField.setText("");
        passwordField.setText("");
        confirmPasswordField.setText("");
        phoneField.setText("");
        addressField.setText("");
        errorLabel.setText(" ");
    }
}
