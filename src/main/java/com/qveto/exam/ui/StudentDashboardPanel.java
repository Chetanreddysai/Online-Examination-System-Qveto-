package com.qveto.exam.ui;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.User;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.util.AppConstants;
import com.qveto.exam.util.SessionManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Student Dashboard Panel (Week 1 Application Shell & Week 4 Candidate Analytics).
 * Displays candidate greeting, profile overview, available examinations catalog,
 * examination guidelines, past assessment history table, and attempt review breakdown.
 */
public class StudentDashboardPanel extends JPanel {

    private final MainFrame mainFrame;
    private final AuthService authService;
    private final ExamService examService;

    private JLabel studentNameLabel;
    private JLabel studentEmailLabel;
    private JTable examsTable;
    private DefaultTableModel examsTableModel;
    private JTextField examSearchField;
    private final List<Exam> cachedAvailableExams = new ArrayList<>();

    // Assessment History
    private JTable historyTable;
    private DefaultTableModel historyTableModel;
    private JTextField historySearchField;
    private JComboBox<String> historyFilterComboBox;
    private JLabel historyCountLabel;
    private final List<ExamResult> currentStudentHistory = new ArrayList<>();
    private final List<Integer> displayedHistoryIndices = new ArrayList<>();

    public StudentDashboardPanel(MainFrame mainFrame, AuthService authService, ExamService examService) {
        this.mainFrame = mainFrame;
        this.authService = authService;
        this.examService = examService;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setBackground(AppConstants.COLOR_BACKGROUND);

        // Top Navigation Bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(AppConstants.COLOR_SECONDARY);
        topBar.setBorder(new EmptyBorder(14, 24, 14, 24));

        JLabel brandLabel = new JLabel("Qveto Candidate Portal — Online Examination Assessment");
        brandLabel.setFont(AppConstants.FONT_HEADER);
        brandLabel.setForeground(Color.WHITE);

        JPanel rightTopPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightTopPanel.setOpaque(false);

        studentNameLabel = new JLabel("Candidate: Student");
        studentNameLabel.setFont(AppConstants.FONT_BODY_BOLD);
        studentNameLabel.setForeground(Color.WHITE);

        JButton profileBtn = new JButton("👤 My Profile & Security");
        profileBtn.setFont(AppConstants.FONT_SMALL);
        profileBtn.setForeground(AppConstants.COLOR_SECONDARY);
        profileBtn.setBackground(Color.WHITE);
        profileBtn.setFocusPainted(false);
        profileBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        profileBtn.addActionListener(e -> new UserProfileDialog(mainFrame, authService, this::refreshData).setVisible(true));

        JButton logoutBtn = new JButton("Sign Out");
        logoutBtn.setFont(AppConstants.FONT_SMALL);
        logoutBtn.setForeground(AppConstants.COLOR_SECONDARY);
        logoutBtn.setBackground(Color.WHITE);
        logoutBtn.setFocusPainted(false);
        logoutBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        logoutBtn.addActionListener(e -> mainFrame.handleLogout());

        rightTopPanel.add(studentNameLabel);
        rightTopPanel.add(profileBtn);
        rightTopPanel.add(logoutBtn);

        topBar.add(brandLabel, BorderLayout.WEST);
        topBar.add(rightTopPanel, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // Content Area
        JPanel contentPanel = new JPanel(new BorderLayout(0, 16));
        contentPanel.setBackground(AppConstants.COLOR_BACKGROUND);
        contentPanel.setBorder(new EmptyBorder(20, 24, 20, 24));

        // Welcome / Profile Banner
        JPanel bannerPanel = new JPanel(new BorderLayout());
        bannerPanel.setBackground(Color.WHITE);
        bannerPanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(16, 20, 16, 20)
        ));

        JPanel bannerText = new JPanel(new GridLayout(2, 1, 0, 4));
        bannerText.setOpaque(false);
        JLabel welcomeMsg = new JLabel("Welcome to your Assessment Dashboard");
        welcomeMsg.setFont(AppConstants.FONT_TITLE);
        welcomeMsg.setForeground(AppConstants.COLOR_PRIMARY);

        studentEmailLabel = new JLabel("Candidate Email: -");
        studentEmailLabel.setFont(AppConstants.FONT_BODY);
        studentEmailLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        bannerText.add(welcomeMsg);
        bannerText.add(studentEmailLabel);
        bannerPanel.add(bannerText, BorderLayout.CENTER);

        contentPanel.add(bannerPanel, BorderLayout.NORTH);

        // Center Split: Left = Available Exams Table, Right = Test Instructions
        JPanel centerSplit = new JPanel(new GridLayout(1, 2, 16, 0));
        centerSplit.setOpaque(false);

        // Left Panel: Available Exams
        JPanel examsPanel = new JPanel(new BorderLayout(0, 10));
        examsPanel.setBackground(Color.WHITE);
        examsPanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(16, 16, 16, 16)
        ));

        JLabel examsHeader = new JLabel("Available Assessments");
        examsHeader.setFont(AppConstants.FONT_HEADER);
        examsHeader.setForeground(AppConstants.COLOR_PRIMARY);

        String[] cols = {"ID", "Assessment Title", "Duration", "Questions", "Max Marks"};
        examsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        examsTable = new JTable(examsTableModel);
        examsTable.setRowHeight(28);
        examsTable.setFont(AppConstants.FONT_BODY);
        examsTable.getTableHeader().setFont(AppConstants.FONT_BODY_BOLD);
        JScrollPane scroll = new JScrollPane(examsTable);
        scroll.setBorder(new LineBorder(AppConstants.COLOR_BORDER, 1));

        JPanel examBtnRow = new JPanel(new GridLayout(1, 2, 8, 0));
        examBtnRow.setOpaque(false);

        JButton previewBtn = new JButton("📋 View Details & Syllabus");
        previewBtn.setFont(AppConstants.FONT_BODY);
        previewBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        previewBtn.addActionListener(e -> {
            int selectedRow = examsTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(this, "Please select an examination from the table to preview details.", "No Exam Selected", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int examId = (Integer) examsTableModel.getValueAt(selectedRow, 0);
            List<Exam> exams = examService.getAvailableExams();
            Exam targetExam = null;
            for (Exam ex : exams) {
                if (ex.getExamId() == examId) {
                    targetExam = ex;
                    break;
                }
            }
            new ExamDetailsDialog((Frame) SwingUtilities.getWindowAncestor(this), targetExam).setVisible(true);
        });

        JButton startTestBtn = new JButton("Start Assessment");
        startTestBtn.setFont(AppConstants.FONT_BODY_BOLD);
        startTestBtn.setForeground(Color.WHITE);
        startTestBtn.setBackground(AppConstants.COLOR_PRIMARY);
        startTestBtn.setFocusPainted(false);
        startTestBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        startTestBtn.addActionListener(e -> {
            int selectedRow = examsTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(this, "Please select an examination from the table above.", "No Exam Selected", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int examId = (Integer) examsTableModel.getValueAt(selectedRow, 0);
            List<Exam> exams = examService.getAvailableExams();
            Exam targetExam = null;
            for (Exam ex : exams) {
                if (ex.getExamId() == examId) {
                    targetExam = ex;
                    break;
                }
            }
            if (targetExam != null) {
                mainFrame.startExam(targetExam);
            }
        });

        examBtnRow.add(previewBtn);
        examBtnRow.add(startTestBtn);

        // Filter toolbar
        JPanel filterToolbar = new JPanel(new BorderLayout(8, 0));
        filterToolbar.setOpaque(false);
        JLabel searchIcon = new JLabel("🔍 Filter: ");
        searchIcon.setFont(AppConstants.FONT_BODY_BOLD);
        searchIcon.setForeground(AppConstants.COLOR_TEXT_PRIMARY);

        examSearchField = new JTextField();
        examSearchField.setFont(AppConstants.FONT_BODY);
        examSearchField.setToolTipText("Filter examinations by title or keyword");
        examSearchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { filterExamsTable(); }
            @Override
            public void removeUpdate(DocumentEvent e) { filterExamsTable(); }
            @Override
            public void changedUpdate(DocumentEvent e) { filterExamsTable(); }
        });

        filterToolbar.add(searchIcon, BorderLayout.WEST);
        filterToolbar.add(examSearchField, BorderLayout.CENTER);

        JPanel tableArea = new JPanel(new BorderLayout(0, 8));
        tableArea.setOpaque(false);
        tableArea.add(filterToolbar, BorderLayout.NORTH);
        tableArea.add(scroll, BorderLayout.CENTER);

        examsPanel.add(examsHeader, BorderLayout.NORTH);
        examsPanel.add(tableArea, BorderLayout.CENTER);
        examsPanel.add(examBtnRow, BorderLayout.SOUTH);

        // Right Panel: Instructions
        JPanel instructionsPanel = new JPanel(new BorderLayout(0, 10));
        instructionsPanel.setBackground(Color.WHITE);
        instructionsPanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(16, 16, 16, 16)
        ));

        JLabel instructionsHeader = new JLabel("Examination Guidelines & Policy");
        instructionsHeader.setFont(AppConstants.FONT_HEADER);
        instructionsHeader.setForeground(AppConstants.COLOR_SECONDARY);

        JTextArea instructionsText = new JTextArea();
        instructionsText.setFont(AppConstants.FONT_BODY);
        instructionsText.setEditable(false);
        instructionsText.setLineWrap(true);
        instructionsText.setWrapStyleWord(true);
        instructionsText.setBackground(Color.WHITE);
        instructionsText.setText(
                "Important Rules for Candidate Assessment:\n\n" +
                "1. Timed Assessments:\n" +
                "   Every examination has a strict duration countdown powered by javax.swing.Timer.\n\n" +
                "2. Answer Persistence:\n" +
                "   Your selected options are saved continuously as you move between Next and Previous questions.\n\n" +
                "3. Auto-Submission at Expiry:\n" +
                "   When the timer reaches 00:00, your exam will be automatically locked and submitted.\n\n" +
                "4. Manual Submission:\n" +
                "   You may finish and submit early with confirmation once all questions are reviewed.\n\n" +
                "5. Post-Submission Integrity:\n" +
                "   Once an assessment is submitted or expired, answer changes are permanently prohibited.\n\n" +
                "6. Scoring & Immediate Result:\n" +
                "   Upon submission, your marks, percentage, and pass/fail status are calculated immediately."
        );

        instructionsPanel.add(instructionsHeader, BorderLayout.NORTH);
        instructionsPanel.add(new JScrollPane(instructionsText), BorderLayout.CENTER);

        centerSplit.add(examsPanel);
        centerSplit.add(instructionsPanel);

        // Tabbed Workspaces for Student
        JTabbedPane studentTabs = new JTabbedPane();
        studentTabs.setFont(AppConstants.FONT_SUBHEADER);
        studentTabs.addTab("Available Examinations", centerSplit);
        studentTabs.addTab("My Assessment History & Reports", createHistoryPanel());

        contentPanel.add(studentTabs, BorderLayout.CENTER);
        add(contentPanel, BorderLayout.CENTER);
    }

    private JPanel createHistoryPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(16, 16, 16, 16)
        ));

        // Header toolbar
        JPanel headerPanel = new JPanel(new BorderLayout(12, 8));
        headerPanel.setOpaque(false);

        JLabel title = new JLabel("My Completed Assessments & Graded Reports");
        title.setFont(AppConstants.FONT_HEADER);
        title.setForeground(AppConstants.COLOR_PRIMARY);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton viewBreakdownBtn = new JButton("🔍 View Performance Breakdown");
        viewBreakdownBtn.setFont(AppConstants.FONT_BODY_BOLD);
        viewBreakdownBtn.setForeground(Color.WHITE);
        viewBreakdownBtn.setBackground(AppConstants.COLOR_PRIMARY);
        viewBreakdownBtn.setFocusPainted(false);
        viewBreakdownBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        viewBreakdownBtn.addActionListener(e -> {
            int selectedRow = historyTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(this, "Please select an attempt from the table below to review answers.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            openAttemptReview(selectedRow);
        });

        JButton refreshBtn = new JButton("🔄 Refresh");
        refreshBtn.setFont(AppConstants.FONT_BODY);
        refreshBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        refreshBtn.addActionListener(e -> refreshData());

        actions.add(viewBreakdownBtn);
        actions.add(refreshBtn);

        headerPanel.add(title, BorderLayout.WEST);
        headerPanel.add(actions, BorderLayout.EAST);

        // Filter toolbar for Assessment History
        JPanel historyToolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        historyToolbar.setOpaque(false);

        JLabel histFilterLbl = new JLabel("Filter:");
        histFilterLbl.setFont(AppConstants.FONT_BODY_BOLD);
        histFilterLbl.setForeground(AppConstants.COLOR_TEXT_PRIMARY);

        historyFilterComboBox = new JComboBox<>(new String[]{
                "All Attempts",
                "✔ Passed Attempts",
                "✘ Failed Attempts"
        });
        historyFilterComboBox.setFont(AppConstants.FONT_BODY);
        historyFilterComboBox.setBackground(Color.WHITE);
        historyFilterComboBox.addActionListener(e -> filterHistoryTable());

        JLabel histSearchLbl = new JLabel("Search:");
        histSearchLbl.setFont(AppConstants.FONT_BODY_BOLD);
        histSearchLbl.setForeground(AppConstants.COLOR_TEXT_PRIMARY);

        historySearchField = new JTextField(15);
        historySearchField.setFont(AppConstants.FONT_BODY);
        historySearchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { filterHistoryTable(); }
            @Override
            public void removeUpdate(DocumentEvent e) { filterHistoryTable(); }
            @Override
            public void changedUpdate(DocumentEvent e) { filterHistoryTable(); }
        });

        historyToolbar.add(histFilterLbl);
        historyToolbar.add(historyFilterComboBox);
        historyToolbar.add(histSearchLbl);
        historyToolbar.add(historySearchField);

        JPanel topContainer = new JPanel(new BorderLayout(0, 6));
        topContainer.setOpaque(false);
        topContainer.add(headerPanel, BorderLayout.NORTH);
        topContainer.add(historyToolbar, BorderLayout.SOUTH);
        panel.add(topContainer, BorderLayout.NORTH);

        // History Table
        String[] cols = {"Result ID", "Assessment Title", "Score Earned", "Max Marks", "Percentage", "Outcome", "Date & Time"};
        historyTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        historyTable = new JTable(historyTableModel);
        historyTable.setRowHeight(30);
        historyTable.setFont(AppConstants.FONT_BODY);
        historyTable.getTableHeader().setFont(AppConstants.FONT_BODY_BOLD);
        historyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(JLabel.CENTER);
        historyTable.getColumnModel().getColumn(0).setCellRenderer(center);
        historyTable.getColumnModel().getColumn(2).setCellRenderer(center);
        historyTable.getColumnModel().getColumn(3).setCellRenderer(center);
        historyTable.getColumnModel().getColumn(4).setCellRenderer(center);
        historyTable.getColumnModel().getColumn(6).setCellRenderer(center);

        // Outcome custom colored renderer
        historyTable.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(JLabel.CENTER);
                setFont(new Font("Segoe UI", Font.BOLD, 12));
                String text = value != null ? value.toString() : "";
                if (text.contains("PASSED")) {
                    setForeground(new Color(5, 150, 105));
                } else if (text.contains("FAILED")) {
                    setForeground(new Color(220, 38, 38));
                } else {
                    setForeground(AppConstants.COLOR_TEXT_PRIMARY);
                }
                return c;
            }
        });

        // Double-click row listener to inspect attempt review dialog
        historyTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && historyTable.getSelectedRow() != -1) {
                    openAttemptReview(historyTable.getSelectedRow());
                }
            }
        });

        JScrollPane scroll = new JScrollPane(historyTable);
        scroll.setBorder(new LineBorder(AppConstants.COLOR_BORDER, 1));

        // Footer status bar
        JPanel footerBar = new JPanel(new BorderLayout());
        footerBar.setOpaque(false);
        footerBar.setBorder(new EmptyBorder(6, 2, 0, 2));

        historyCountLabel = new JLabel("Showing 0 of 0 recorded attempts");
        historyCountLabel.setFont(AppConstants.FONT_SMALL);
        historyCountLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        JLabel doubleClickTip = new JLabel("💡 Tip: Double-click any attempt row to review question-by-question breakdown.");
        doubleClickTip.setFont(AppConstants.FONT_SMALL);
        doubleClickTip.setForeground(AppConstants.COLOR_TEXT_MUTED);

        footerBar.add(historyCountLabel, BorderLayout.WEST);
        footerBar.add(doubleClickTip, BorderLayout.EAST);

        panel.add(scroll, BorderLayout.CENTER);
        panel.add(footerBar, BorderLayout.SOUTH);

        return panel;
    }

    public void openAttemptReview(int selectedRow) {
        if (selectedRow < 0 || selectedRow >= displayedHistoryIndices.size()) {
            JOptionPane.showMessageDialog(this, "Please select an attempt from the table below to review answers.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int actualIndex = displayedHistoryIndices.get(selectedRow);
        if (actualIndex >= 0 && actualIndex < currentStudentHistory.size()) {
            ExamResult res = currentStudentHistory.get(actualIndex);
            new AttemptReviewDialog((Frame) SwingUtilities.getWindowAncestor(this), res, examService).setVisible(true);
        }
    }

    public void refreshData() {
        User user = SessionManager.getCurrentUser();
        if (user != null) {
            studentNameLabel.setText("Candidate: " + user.getFullName());
            studentEmailLabel.setText("Candidate Email: " + user.getEmail() + " | Role: Student");
        }

        // 1. Refresh available exams
        cachedAvailableExams.clear();
        List<Exam> exams = examService.getAvailableExams();
        cachedAvailableExams.addAll(exams);
        filterExamsTable();
        if (examsTable.getRowCount() > 0) {
            examsTable.setRowSelectionInterval(0, 0);
        }

        // 2. Refresh student history
        currentStudentHistory.clear();
        int userId = user != null ? user.getUserId() : 2;
        List<ExamResult> history = examService.getStudentHistory(userId);
        currentStudentHistory.addAll(history);
        filterHistoryTable();
    }

    /**
     * Filters the candidate assessment history table dynamically by outcome and keyword query.
     */
    public void filterHistoryTable() {
        if (historyTableModel == null) return;
        historyTableModel.setRowCount(0);
        displayedHistoryIndices.clear();

        String filter = historyFilterComboBox != null && historyFilterComboBox.getSelectedItem() != null
                ? historyFilterComboBox.getSelectedItem().toString()
                : "All Attempts";
        String query = historySearchField != null ? historySearchField.getText().trim().toLowerCase() : "";

        for (int i = 0; i < currentStudentHistory.size(); i++) {
            ExamResult r = currentStudentHistory.get(i);
            boolean isPassed = r.isPassed();

            boolean matchesOutcome = true;
            if (filter.contains("Passed")) {
                matchesOutcome = isPassed;
            } else if (filter.contains("Failed")) {
                matchesOutcome = !isPassed;
            }

            if (!matchesOutcome) continue;

            if (!query.isEmpty()) {
                String title = r.getExamTitle() != null ? r.getExamTitle().toLowerCase() : "";
                String date = r.getGradedAt() != null ? r.getGradedAt().toString().toLowerCase() : "";
                String idStr = String.valueOf(r.getResultId());
                if (!title.contains(query) && !date.contains(query) && !idStr.contains(query)) {
                    continue;
                }
            }

            displayedHistoryIndices.add(i);
            historyTableModel.addRow(new Object[]{
                    r.getResultId(),
                    r.getExamTitle() != null ? r.getExamTitle() : "Assessment #" + r.getExamId(),
                    String.format("%.1f", r.getScore()),
                    String.format("%.1f", r.getTotalMarks()),
                    String.format("%.1f%%", r.getPercentage()),
                    r.isPassed() ? "✔ PASSED" : "✘ FAILED",
                    r.getGradedAt() != null ? r.getGradedAt().toString() : "Recent"
            });
        }

        if (historyCountLabel != null) {
            historyCountLabel.setText(String.format("Showing %d of %d recorded attempts (Filter: %s)",
                    historyTableModel.getRowCount(), currentStudentHistory.size(), filter));
        }
    }

    /**
     * Filters the available examinations table dynamically by keyword in title or description.
     */
    public void filterExamsTable() {
        String keyword = examSearchField != null ? examSearchField.getText().trim().toLowerCase() : "";
        examsTableModel.setRowCount(0);
        for (Exam ex : cachedAvailableExams) {
            boolean matches = keyword.isEmpty() ||
                    ex.getTitle().toLowerCase().contains(keyword) ||
                    (ex.getDescription() != null && ex.getDescription().toLowerCase().contains(keyword));
            if (matches) {
                examsTableModel.addRow(new Object[]{
                        ex.getExamId(),
                        ex.getTitle(),
                        ex.getDurationMinutes() + " mins",
                        ex.getTotalQuestions() + " MCQs",
                        ex.getTotalMarks() + " pts"
                });
            }
        }
    }

    public JTable getExamsTable() {
        return examsTable;
    }

    public JTextField getExamSearchField() {
        return examSearchField;
    }

    public List<Exam> getCachedAvailableExams() {
        return Collections.unmodifiableList(cachedAvailableExams);
    }

    public JTable getHistoryTable() {
        return historyTable;
    }

    public DefaultTableModel getHistoryTableModel() {
        return historyTableModel;
    }

    public JTextField getHistorySearchField() {
        return historySearchField;
    }

    public JComboBox<String> getHistoryFilterComboBox() {
        return historyFilterComboBox;
    }

    public JLabel getHistoryCountLabel() {
        return historyCountLabel;
    }

    public List<ExamResult> getCurrentStudentHistory() {
        return Collections.unmodifiableList(currentStudentHistory);
    }

    public List<Integer> getDisplayedHistoryIndices() {
        return Collections.unmodifiableList(displayedHistoryIndices);
    }
}
