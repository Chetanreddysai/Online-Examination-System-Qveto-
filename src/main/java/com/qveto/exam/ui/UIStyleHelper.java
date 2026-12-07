package com.qveto.exam.ui;

import com.qveto.exam.util.AppConstants;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;

/**
 * Shared Swing styling utility providing anti-aliased rounded borders,
 * custom zebra-striped and semantic badge table cell renderers,
 * input field styling, and empty-state placeholder wrappers.
 */
public final class UIStyleHelper {

    public static final int DEFAULT_CARD_RADIUS = 12;
    public static final int DEFAULT_INPUT_RADIUS = 8;

    private static final Color ZEBRA_ALT_BG = new Color(249, 250, 251);
    private static final Color SELECTION_BG = new Color(219, 234, 254);
    private static final Color HEADER_BG = new Color(248, 250, 252);

    private UIStyleHelper() {}

    /**
     * Anti-aliased rounded border for cards, banners, and input fields.
     */
    public static class RoundedBorder extends AbstractBorder {
        private final Color borderColor;
        private final int radius;
        private final int thickness;

        public RoundedBorder(Color borderColor, int radius, int thickness) {
            this.borderColor = borderColor != null ? borderColor : AppConstants.COLOR_BORDER;
            this.radius = Math.max(0, radius);
            this.thickness = Math.max(1, thickness);
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(borderColor);
            g2.setStroke(new BasicStroke(thickness));
            int offset = thickness / 2;
            g2.drawRoundRect(x + offset, y + offset, width - thickness - 1, height - thickness - 1, radius, radius);
            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            int pad = Math.max(2, thickness + 1);
            return new Insets(pad, pad, pad, pad);
        }

        @Override
        public Insets getBorderInsets(Component c, Insets insets) {
            int pad = Math.max(2, thickness + 1);
            insets.set(pad, pad, pad, pad);
            return insets;
        }

        public int getRadius() {
            return radius;
        }

        public Color getBorderColor() {
            return borderColor;
        }
    }

    /**
     * Creates a compound rounded border with inner padding for cards and panels.
     */
    public static Border createRoundedCardBorder(Color borderColor, int radius, int padV, int padH) {
        return BorderFactory.createCompoundBorder(
                new RoundedBorder(borderColor, radius, 1),
                new EmptyBorder(padV, padH, padV, padH)
        );
    }

    /**
     * Creates a standard rounded card border with default corner radius (12px).
     */
    public static Border createRoundedCardBorder(int padV, int padH) {
        return createRoundedCardBorder(AppConstants.COLOR_BORDER, DEFAULT_CARD_RADIUS, padV, padH);
    }

    /**
     * Creates a rounded input field border with comfortable horizontal spacing.
     */
    public static Border createRoundedInputBorder() {
        return createRoundedCardBorder(AppConstants.COLOR_BORDER, DEFAULT_INPUT_RADIUS, 5, 10);
    }

    /**
     * Applies consistent modern table styling: row height, soft selection,
     * horizontal grid dividers, styled header, and zebra-striped default cell renderer.
     */
    public static void applyModernTableStyling(JTable table) {
        if (table == null) return;
        table.setRowHeight(32);
        table.setFont(AppConstants.FONT_BODY);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(AppConstants.COLOR_BORDER);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(SELECTION_BG);
        table.setSelectionForeground(AppConstants.COLOR_TEXT_PRIMARY);
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        if (header != null) {
            header.setFont(AppConstants.FONT_BODY_BOLD);
            header.setBackground(HEADER_BG);
            header.setForeground(AppConstants.COLOR_TEXT_PRIMARY);
            header.setPreferredSize(new Dimension(header.getPreferredSize().width, 36));
        }

        table.setDefaultRenderer(Object.class, new ZebraTableCellRenderer(JLabel.LEFT));
    }

    /**
     * Zebra-striped table cell renderer with horizontal padding and alignment support.
     */
    public static class ZebraTableCellRenderer extends DefaultTableCellRenderer {
        private final int alignment;

        public ZebraTableCellRenderer(int alignment) {
            this.alignment = alignment;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(alignment);
            setBorder(new EmptyBorder(0, 10, 0, 10));
            if (!isSelected) {
                c.setBackground(row % 2 == 0 ? Color.WHITE : ZEBRA_ALT_BG);
                c.setForeground(AppConstants.COLOR_TEXT_PRIMARY);
            } else {
                c.setBackground(SELECTION_BG);
                c.setForeground(AppConstants.COLOR_TEXT_PRIMARY);
            }
            return c;
        }
    }

    /**
     * Semantic status/outcome renderer with zebra background striping and high-contrast colors
     * for Passed/Correct/Active, Failed/Incorrect/Inactive, and Protected/Skipped states.
     */
    public static class StatusBadgeCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(JLabel.CENTER);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setBorder(new EmptyBorder(0, 8, 0, 8));

            String text = value != null ? value.toString() : "";
            if (!isSelected) {
                c.setBackground(row % 2 == 0 ? Color.WHITE : ZEBRA_ALT_BG);
            } else {
                c.setBackground(SELECTION_BG);
            }

            if (text.contains("Correct") || text.contains("PASSED") || "Active".equalsIgnoreCase(text)) {
                setForeground(new Color(5, 150, 105));
            } else if (text.contains("Incorrect") || text.contains("FAILED") || "Inactive".equalsIgnoreCase(text)) {
                setForeground(new Color(220, 38, 38));
            } else if (text.contains("Protected") || text.contains("Pending")) {
                setForeground(new Color(180, 83, 9));
            } else if (text.contains("Skipped")) {
                setForeground(AppConstants.COLOR_TEXT_MUTED);
            } else {
                setForeground(AppConstants.COLOR_TEXT_PRIMARY);
            }
            return c;
        }
    }

    /**
     * Creates a visually distinct Empty State placeholder panel displayed when tables have zero rows.
     */
    public static JPanel createEmptyStatePanel(String iconEmoji, String titleText, String subtitleText) {
        JPanel container = new JPanel(new GridBagLayout());
        container.setBackground(Color.WHITE);
        container.setBorder(createRoundedCardBorder(AppConstants.COLOR_BORDER, DEFAULT_CARD_RADIUS, 24, 24));

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);

        JLabel iconLbl = new JLabel(iconEmoji != null ? iconEmoji : "📭", JLabel.CENTER);
        iconLbl.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 36));
        iconLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel titleLbl = new JLabel(titleText != null ? titleText : "No Records Available", JLabel.CENTER);
        titleLbl.setFont(AppConstants.FONT_SUBHEADER);
        titleLbl.setForeground(AppConstants.COLOR_TEXT_PRIMARY);
        titleLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subLbl = new JLabel(subtitleText != null ? subtitleText : "Adjust your filters or check back later.", JLabel.CENTER);
        subLbl.setFont(AppConstants.FONT_SMALL);
        subLbl.setForeground(AppConstants.COLOR_TEXT_MUTED);
        subLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        stack.add(iconLbl);
        stack.add(Box.createVerticalStrut(8));
        stack.add(titleLbl);
        stack.add(Box.createVerticalStrut(4));
        stack.add(subLbl);

        container.add(stack);
        return container;
    }

    /**
     * CardLayout container toggling smoothly between a table scroll pane and an empty-state placeholder.
     */
    public static class TableEmptyStateContainer extends JPanel {
        private static final String CARD_TABLE = "CARD_TABLE";
        private static final String CARD_EMPTY = "CARD_EMPTY";

        private final CardLayout layout = new CardLayout();
        private final JTable table;
        private final JPanel emptyStatePanel;
        private boolean showingEmptyState;

        public TableEmptyStateContainer(JTable table, String emptyIcon, String emptyTitle, String emptySubtitle) {
            this.table = table;
            setLayout(layout);
            setOpaque(false);

            JScrollPane scrollPane = new JScrollPane(table);
            scrollPane.setBorder(new RoundedBorder(AppConstants.COLOR_BORDER, DEFAULT_INPUT_RADIUS, 1));
            scrollPane.getViewport().setBackground(Color.WHITE);

            this.emptyStatePanel = createEmptyStatePanel(emptyIcon, emptyTitle, emptySubtitle);

            add(scrollPane, CARD_TABLE);
            add(emptyStatePanel, CARD_EMPTY);
            syncVisibility();
        }

        public boolean syncVisibility() {
            boolean isEmpty = (table == null || table.getRowCount() == 0);
            this.showingEmptyState = isEmpty;
            layout.show(this, isEmpty ? CARD_EMPTY : CARD_TABLE);
            return isEmpty;
        }

        public boolean isShowingEmptyState() {
            return showingEmptyState;
        }

        public JPanel getEmptyStatePanel() {
            return emptyStatePanel;
        }
    }

    /**
     * Cross-platform modern rounded button UI that paints explicit background and
     * high-contrast foreground colors reliably even under native Windows LookAndFeel.
     */
    public static class ModernButtonUI extends BasicButtonUI {
        private final int radius;
        private final Color outlineColor;

        public ModernButtonUI(int radius, Color outlineColor) {
            this.radius = Math.max(0, radius);
            this.outlineColor = outlineColor;
        }

        @Override
        public void paint(Graphics g, JComponent c) {
            AbstractButton b = (AbstractButton) c;
            ButtonModel model = b.getModel();

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color baseBg = b.getBackground() != null ? b.getBackground() : new Color(248, 250, 252);
            Color fill;
            if (!b.isEnabled()) {
                fill = new Color(229, 231, 235);
            } else if (model.isPressed()) {
                fill = adjustBrightness(baseBg, -22);
            } else if (model.isRollover()) {
                fill = adjustBrightness(baseBg, -12);
            } else {
                fill = baseBg;
            }

            int w = c.getWidth();
            int h = c.getHeight();
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, w - 1, h - 1, radius, radius);

            if (outlineColor != null) {
                g2.setColor(b.isEnabled() ? outlineColor : AppConstants.COLOR_BORDER);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, radius, radius);
            }

            g2.dispose();

            // Paint label with readable disabled color if inactive
            Color origFg = b.getForeground();
            if (!b.isEnabled()) {
                b.setForeground(new Color(148, 163, 184));
            }
            super.paint(g, c);
            if (!b.isEnabled()) {
                b.setForeground(origFg);
            }
        }

        private static Color adjustBrightness(Color c, int delta) {
            int r = Math.max(0, Math.min(255, c.getRed() + delta));
            int g = Math.max(0, Math.min(255, c.getGreen() + delta));
            int b = Math.max(0, Math.min(255, c.getBlue() + delta));
            return new Color(r, g, b);
        }

        public int getRadius() {
            return radius;
        }
    }

    /**
     * Styles a primary solid action button with high-contrast white text and rounded fill.
     */
    public static void stylePrimaryButton(JButton btn, Color backgroundColor) {
        if (btn == null) return;
        Color bg = backgroundColor != null ? backgroundColor : AppConstants.COLOR_PRIMARY;
        btn.setUI(new ModernButtonUI(DEFAULT_INPUT_RADIUS, null));
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFont(AppConstants.FONT_BODY_BOLD);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setRolloverEnabled(true);
        btn.setBorder(new EmptyBorder(8, 16, 8, 16));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    /**
     * Styles a high-contrast secondary/outline button (crisp surface, dark legible text, visible border).
     */
    public static void styleSecondaryButton(JButton btn) {
        styleTintedButton(btn, new Color(248, 250, 252), AppConstants.COLOR_TEXT_PRIMARY, new Color(203, 213, 225));
    }

    /**
     * Styles a tinted or header-contrasting button with explicit fill, text, and outline colors.
     */
    public static void styleTintedButton(JButton btn, Color bg, Color fg, Color outline) {
        if (btn == null) return;
        btn.setUI(new ModernButtonUI(DEFAULT_INPUT_RADIUS, outline));
        btn.setBackground(bg != null ? bg : Color.WHITE);
        btn.setForeground(fg != null ? fg : AppConstants.COLOR_TEXT_PRIMARY);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setRolloverEnabled(true);
        btn.setBorder(new EmptyBorder(7, 14, 7, 14));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    /**
     * Styles a compact Question Palette grid tile so dynamic colors (Gray/Blue/Green/Amber)
     * render consistently across Windows and cross-platform LookAndFeels.
     */
    public static void stylePaletteButton(JButton btn) {
        if (btn == null) return;
        btn.setUI(new ModernButtonUI(6, new Color(203, 213, 225)));
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setRolloverEnabled(true);
        btn.setBorder(new EmptyBorder(6, 4, 6, 4));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    /**
     * Wraps a field label and input component in a centered BorderLayout group
     * so labels align flush with the left edge of inputs inside BoxLayout cards.
     */
    public static JPanel createLabeledFieldGroup(JLabel label, JComponent inputComponent, int width) {
        JPanel group = new JPanel(new BorderLayout(0, 5));
        group.setOpaque(false);
        group.setAlignmentX(Component.CENTER_ALIGNMENT);

        if (label != null) {
            label.setFont(AppConstants.FONT_BODY_BOLD);
            label.setForeground(AppConstants.COLOR_TEXT_PRIMARY);
            label.setHorizontalAlignment(SwingConstants.LEFT);
            group.add(label, BorderLayout.NORTH);
        }
        if (inputComponent != null) {
            group.add(inputComponent, BorderLayout.CENTER);
        }

        int prefHeight = group.getPreferredSize().height;
        group.setPreferredSize(new Dimension(width, prefHeight));
        group.setMaximumSize(new Dimension(width, prefHeight));
        return group;
    }

    /**
     * Reusable password field container with an integrated Show/Hide visibility toggle button.
     */
    public static class PasswordToggleField extends JPanel {
        private final JPasswordField passwordField;
        private final JButton toggleButton;
        private final char defaultEchoChar;
        private boolean passwordVisible = false;

        public PasswordToggleField(JPasswordField passwordField, int width, int height) {
            this.passwordField = passwordField;
            this.defaultEchoChar = passwordField.getEchoChar() != 0 ? passwordField.getEchoChar() : '\u2022';

            setLayout(new BorderLayout(6, 0));
            setOpaque(false);
            setAlignmentX(Component.CENTER_ALIGNMENT);
            setPreferredSize(new Dimension(width, height));
            setMaximumSize(new Dimension(width, height));

            passwordField.setFont(AppConstants.FONT_BODY);
            passwordField.setBorder(createRoundedInputBorder());

            toggleButton = new JButton("Show");
            styleSecondaryButton(toggleButton);
            toggleButton.setFont(AppConstants.FONT_SMALL);
            toggleButton.setPreferredSize(new Dimension(68, height));
            toggleButton.setToolTipText("Show or hide password characters");
            toggleButton.addActionListener(e -> setPasswordVisible(!passwordVisible));

            add(passwordField, BorderLayout.CENTER);
            add(toggleButton, BorderLayout.EAST);
        }

        public void setPasswordVisible(boolean visible) {
            this.passwordVisible = visible;
            passwordField.setEchoChar(visible ? (char) 0 : defaultEchoChar);
            toggleButton.setText(visible ? "Hide" : "Show");
        }

        public boolean isPasswordVisible() {
            return passwordVisible;
        }

        public JPasswordField getPasswordField() {
            return passwordField;
        }

        public JButton getToggleButton() {
            return toggleButton;
        }
    }
}
