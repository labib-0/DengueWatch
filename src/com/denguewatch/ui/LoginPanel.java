package com.denguewatch.ui;

import com.denguewatch.model.User;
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
 * Initial login screen allowing sign-in, resident registration, or guest browsing.
 */
public class LoginPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final AuthService authService;
    private final MainFrame mainFrame;

    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JLabel errorLabel = new JLabel(" ");

    public LoginPanel(AuthService authService, MainFrame mainFrame) {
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
                BorderFactory.createEmptyBorder(28, 34, 26, 34)));
        card.setPreferredSize(new Dimension(470, 500));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;

        JLabel heading = new JLabel("DengueWatch Dhaka");
        heading.setFont(new Font("SansSerif", Font.BOLD, 24));
        heading.setForeground(UiStyle.BRAND_NAVY);
        gbc.gridy = 0;
        card.add(heading, gbc);

        JLabel subtitle = new JLabel("Check dengue risk in your area and report problems.");
        subtitle.setFont(UiStyle.BODY_FONT);
        subtitle.setForeground(UiStyle.TEXT_MUTED);
        gbc.gridy = 1;
        card.add(subtitle, gbc);

        JLabel userLabel = new JLabel("Username");
        userLabel.setFont(UiStyle.BODY_BOLD);
        usernameField.setFont(UiStyle.BODY_FONT);
        usernameField.setPreferredSize(new Dimension(220, 40));

        gbc.gridwidth = 1;
        gbc.weightx = 0.3;
        gbc.gridy = 2;
        gbc.gridx = 0;
        card.add(userLabel, gbc);
        gbc.weightx = 0.7;
        gbc.gridx = 1;
        card.add(usernameField, gbc);

        JLabel passLabel = new JLabel("Password");
        passLabel.setFont(UiStyle.BODY_BOLD);
        passwordField.setFont(UiStyle.BODY_FONT);
        passwordField.setPreferredSize(new Dimension(220, 40));

        gbc.weightx = 0.3;
        gbc.gridy = 3;
        gbc.gridx = 0;
        card.add(passLabel, gbc);
        gbc.weightx = 0.7;
        gbc.gridx = 1;
        card.add(passwordField, gbc);

        errorLabel.setForeground(UiStyle.STATUS_RED);
        errorLabel.setFont(UiStyle.BODY_FONT);
        gbc.gridy = 4;
        gbc.gridx = 0;
        gbc.gridwidth = 2;
        card.add(errorLabel, gbc);

        JButton loginBtn = new JButton("Log in");
        UiStyle.stylePrimaryButton(loginBtn, 44);
        loginBtn.addActionListener(e -> handleLogin());
        gbc.gridy = 5;
        card.add(loginBtn, gbc);

        JButton registerBtn = new JButton("Create a new resident account");
        UiStyle.styleSecondaryButton(registerBtn, 42);
        registerBtn.addActionListener(e -> {
            clearForm();
            mainFrame.showRegisterScreen();
        });
        gbc.gridy = 6;
        card.add(registerBtn, gbc);

        JButton guestBtn = new JButton("Continue as guest");
        UiStyle.styleSecondaryButton(guestBtn, 42);
        guestBtn.addActionListener(e -> {
            clearForm();
            mainFrame.loginAsGuest();
        });
        gbc.gridy = 7;
        card.add(guestBtn, gbc);

        JLabel demoAccounts = new JLabel(
                "<html><b>Demo logins (password: 1234):</b><br/>"
                + "Resident: <code>resident</code> &nbsp;|&nbsp; "
                + "Officer: <code>officer</code> &nbsp;|&nbsp; "
                + "Cleaner: <code>cleaner</code></html>");
        demoAccounts.setFont(new Font("SansSerif", Font.PLAIN, 12));
        demoAccounts.setForeground(UiStyle.TEXT_MUTED);
        demoAccounts.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(10, 0, 0, 0)));
        gbc.gridy = 8;
        card.add(demoAccounts, gbc);

        passwordField.addActionListener(e -> handleLogin());
        add(card);
    }

    private void handleLogin() {
        try {
            String username = usernameField.getText();
            String password = new String(passwordField.getPassword());
            User user = authService.login(username, password);
            clearForm();
            mainFrame.onUserAuthenticated(user);
        } catch (IllegalArgumentException ex) {
            errorLabel.setText(ex.getMessage());
        }
    }

    public void clearForm() {
        usernameField.setText("");
        passwordField.setText("");
        errorLabel.setText(" ");
    }
}
