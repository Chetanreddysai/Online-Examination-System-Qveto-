package com.qveto.exam.ui;

import com.qveto.exam.service.AuthService;
import com.qveto.exam.util.AppConstants;
import com.qveto.exam.validation.ValidationResult;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;

/**
 * Student Registration screen with real-time validation and error notifications.
 */
public class RegisterPanel extends JPanel {

    private final MainFrame mainFrame;
    private final AuthService authService;

    private JTextField nameField;
    private JTextField emailField;
    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;
    private UIStyleHelper.PasswordToggleField passwordToggleField;
    private UIStyleHelper.PasswordToggleField confirmToggleField;
    private JTextField phoneField;
    private JLabel statusLabel;

    public RegisterPanel(MainFrame mainFrame, AuthService authService) {
        this.mainFrame = mainFrame;
        this.authService = authService;
        initUI();
    }

    private void initUI() {
        setLayout(new GridBagLayout());
        setBackground(AppConstants.COLOR_BACKGROUND);

        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(AppConstants.COLOR_CARD_BG);
        card.setBorder(UIStyleHelper.createRoundedCardBorder(28, 40));
        card.setPreferredSize(new Dimension(480, 620));
        card.setMaximumSize(new Dimension(480, 620));

        // Header
        JLabel titleLabel = new JLabel("Create Student Account");
        titleLabel.setFont(AppConstants.FONT_TITLE);
        titleLabel.setForeground(AppConstants.COLOR_PRIMARY);
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitleLabel = new JLabel("Join Qveto Examination System to attend assessments");
        subtitleLabel.setFont(AppConstants.FONT_SMALL);
        subtitleLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);
        subtitleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        statusLabel = new JLabel(" ");
        statusLabel.setFont(AppConstants.FONT_BODY);
        statusLabel.setForeground(AppConstants.COLOR_DANGER);
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Fields
        nameField = createStyledTextField();
        emailField = createStyledTextField();
        passwordField = new JPasswordField();
        confirmPasswordField = new JPasswordField();
        passwordToggleField = new UIStyleHelper.PasswordToggleField(passwordField, 400, 36);
        confirmToggleField = new UIStyleHelper.PasswordToggleField(confirmPasswordField, 400, 36);
        phoneField = createStyledTextField();

        // Register Button
        JButton registerBtn = new JButton("Create Account");
        UIStyleHelper.stylePrimaryButton(registerBtn, AppConstants.COLOR_SECONDARY);
        registerBtn.setFont(AppConstants.FONT_HEADER);
        registerBtn.setPreferredSize(new Dimension(400, 40));
        registerBtn.setMaximumSize(new Dimension(400, 40));
        registerBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        registerBtn.addActionListener(e -> performRegistration());

        // Back to Login Button
        JButton backBtn = new JButton("← Back to Sign In");
        backBtn.setFont(AppConstants.FONT_BODY);
        backBtn.setForeground(AppConstants.COLOR_PRIMARY);
        backBtn.setContentAreaFilled(false);
        backBtn.setBorderPainted(false);
        backBtn.setFocusPainted(false);
        backBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        backBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        backBtn.addActionListener(e -> {
            resetFields();
            mainFrame.showCard(AppConstants.CARD_LOGIN);
        });

        // Assemble Layout
        card.add(titleLabel);
        card.add(Box.createRigidArea(new Dimension(0, 4)));
        card.add(subtitleLabel);
        card.add(Box.createRigidArea(new Dimension(0, 10)));
        card.add(statusLabel);
        card.add(Box.createRigidArea(new Dimension(0, 10)));

        card.add(UIStyleHelper.createLabeledFieldGroup(new JLabel("Full Legal Name"), nameField, 400));
        card.add(Box.createRigidArea(new Dimension(0, 10)));

        card.add(UIStyleHelper.createLabeledFieldGroup(new JLabel("Email Address"), emailField, 400));
        card.add(Box.createRigidArea(new Dimension(0, 10)));

        card.add(UIStyleHelper.createLabeledFieldGroup(new JLabel("Mobile Phone (Optional)"), phoneField, 400));
        card.add(Box.createRigidArea(new Dimension(0, 10)));

        card.add(UIStyleHelper.createLabeledFieldGroup(new JLabel("Password (Min. 6 characters)"), passwordToggleField, 400));
        card.add(Box.createRigidArea(new Dimension(0, 10)));

        card.add(UIStyleHelper.createLabeledFieldGroup(new JLabel("Confirm Password"), confirmToggleField, 400));
        card.add(Box.createRigidArea(new Dimension(0, 18)));

        card.add(registerBtn);
        card.add(Box.createRigidArea(new Dimension(0, 8)));
        card.add(backBtn);

        add(card);
    }

    private JTextField createStyledTextField() {
        JTextField field = new JTextField();
        field.setFont(AppConstants.FONT_BODY);
        field.setPreferredSize(new Dimension(400, 36));
        field.setMaximumSize(new Dimension(400, 36));
        field.setBorder(UIStyleHelper.createRoundedInputBorder());
        return field;
    }

    private void performRegistration() {
        String name = nameField.getText();
        String email = emailField.getText();
        String pass = new String(passwordField.getPassword());
        String confirm = new String(confirmPasswordField.getPassword());
        String phone = phoneField.getText();

        ValidationResult result = authService.register(name, email, pass, confirm, phone);
        if (!result.isValid()) {
            statusLabel.setForeground(AppConstants.COLOR_DANGER);
            statusLabel.setText(result.getFirstError());
            return;
        }

        JOptionPane.showMessageDialog(
                this,
                "Student account created successfully!\nPlease sign in with your email and password.",
                "Registration Successful",
                JOptionPane.INFORMATION_MESSAGE
        );

        resetFields();
        mainFrame.showCard(AppConstants.CARD_LOGIN);
    }

    public void resetFields() {
        nameField.setText("");
        emailField.setText("");
        passwordField.setText("");
        confirmPasswordField.setText("");
        if (passwordToggleField != null) passwordToggleField.setPasswordVisible(false);
        if (confirmToggleField != null) confirmToggleField.setPasswordVisible(false);
        phoneField.setText("");
        statusLabel.setText(" ");
    }

    public UIStyleHelper.PasswordToggleField getPasswordToggleField() {
        return passwordToggleField;
    }
}
