package com.qveto.exam.ui;

import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Question;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.util.AppConstants;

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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Modal dialog displaying detailed question-by-question breakdown,
 * outcome filtering, keyword searching, scorecards, and conceptual rationale
 * for any past examination attempt.
 */
public class AttemptReviewDialog extends JDialog {

    private final ExamResult result;
    private final List<Question> questions;
    private final Map<Integer, String> answers;

    private JTable table;
    private DefaultTableModel model;
    private JComboBox<String> filterComboBox;
    private JTextField searchField;
    private JLabel filterStatusLabel;
    private JButton inspectBtn;
    private JProgressBar progressBar;

    private final List<Integer> displayedQuestionIndices = new ArrayList<>();

    public AttemptReviewDialog(Frame owner, ExamResult result, ExamService examService) {
        this((Window) owner, result,
                examService != null && result != null ? examService.getQuestionsForExam(result.getExamId()) : Collections.emptyList(),
                examService != null && result != null ? examService.getAnswersForAttempt(result.getAttemptId()) : Collections.emptyMap());
    }

    public AttemptReviewDialog(Window owner, ExamResult result, ExamService examService) {
        this(owner, result,
                examService != null && result != null ? examService.getQuestionsForExam(result.getExamId()) : Collections.emptyList(),
                examService != null && result != null ? examService.getAnswersForAttempt(result.getAttemptId()) : Collections.emptyMap());
    }

    public AttemptReviewDialog(Frame owner, ExamResult result, List<Question> questions, Map<Integer, String> answers) {
        this((Window) owner, result, questions, answers);
    }

    public AttemptReviewDialog(Window owner, ExamResult result, List<Question> questions, Map<Integer, String> answers) {
        super(owner instanceof Frame ? (Frame) owner : null, "Assessment Performance & Attempt Review", ModalityType.APPLICATION_MODAL);
        this.result = result;
        this.questions = questions != null ? new ArrayList<>(questions) : Collections.emptyList();
        this.answers = answers != null ? answers : Collections.emptyMap();

        setSize(860, 620);
        setLocationRelativeTo(owner);
        initUI();
        applyFilter();
    }

    private void initUI() {
        JPanel mainPanel = new JPanel(new BorderLayout(0, 14));
        mainPanel.setBackground(AppConstants.COLOR_CARD_BG);
        mainPanel.setBorder(new EmptyBorder(18, 22, 18, 22));

        // 1. Header with Result Summary & Status Badge
        JPanel headerPanel = new JPanel(new BorderLayout(12, 0));
        headerPanel.setOpaque(false);

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 4));
        titles.setOpaque(false);

        String examTitle = result != null && result.getExamTitle() != null ? result.getExamTitle() : "Assessment Performance Breakdown";
        JLabel titleLbl = new JLabel(examTitle);
        titleLbl.setFont(AppConstants.FONT_HEADER);
        titleLbl.setForeground(AppConstants.COLOR_PRIMARY);

        String dateStr = result != null && result.getGradedAt() != null
                ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(result.getGradedAt())
                : "Recent Attempt";
        String candidateName = result != null && result.getStudentName() != null ? result.getStudentName() : "Candidate";
        int attemptId = result != null ? result.getAttemptId() : 0;

        JLabel subLbl = new JLabel(String.format("Candidate: %s  |  Attempt Reference: #%d  |  Graded: %s",
                candidateName, attemptId, dateStr));
        subLbl.setFont(AppConstants.FONT_SMALL);
        subLbl.setForeground(AppConstants.COLOR_TEXT_MUTED);

        titles.add(titleLbl);
        titles.add(subLbl);

        // Status Badge
        boolean passed = result != null && result.isPassed();
        JLabel badge = new JLabel(passed ? "  🏆 PASSED  " : "  ⚠️ FAILED  ", JLabel.CENTER);
        badge.setFont(new Font("Segoe UI", Font.BOLD, 14));
        badge.setOpaque(true);
        if (passed) {
            badge.setBackground(new Color(236, 253, 245));
            badge.setForeground(new Color(6, 95, 70));
            badge.setBorder(new LineBorder(new Color(167, 243, 208), 1, true));
        } else {
            badge.setBackground(new Color(254, 242, 242));
            badge.setForeground(new Color(153, 27, 27));
            badge.setBorder(new LineBorder(new Color(254, 202, 202), 1, true));
        }

        headerPanel.add(titles, BorderLayout.WEST);
        headerPanel.add(badge, BorderLayout.EAST);

        // 2. Metrics Bar (4 KPI Cards) & Threshold Progress Bar
        JPanel summaryWrapper = new JPanel(new BorderLayout(0, 10));
        summaryWrapper.setOpaque(false);

        JPanel metricsBar = new JPanel(new GridLayout(1, 4, 12, 0));
        metricsBar.setOpaque(false);

        double score = result != null ? result.getScore() : 0.0;
        double totalMarks = result != null ? result.getTotalMarks() : 0.0;
        double percentage = result != null ? result.getPercentage() : 0.0;
        int correct = result != null ? result.getCorrectCount() : 0;
        int incorrect = result != null ? result.getIncorrectCount() : 0;
        int answered = result != null ? result.getAnsweredCount() : (correct + incorrect);
        int totalQ = result != null ? result.getTotalQuestions() : questions.size();
        int skipped = Math.max(0, totalQ - answered);

        metricsBar.add(createMiniCard("Total Score", String.format("%.1f / %.1f pts", score, totalMarks), AppConstants.COLOR_PRIMARY));
        metricsBar.add(createMiniCard("Percentage", String.format("%.1f%%", percentage), AppConstants.COLOR_SECONDARY));
        metricsBar.add(createMiniCard("Accuracy", String.format("%d Correct | %d Incorrect", correct, incorrect), new Color(16, 185, 129)));
        metricsBar.add(createMiniCard("Attempt Ratio", String.format("%d Answered | %d Skipped", answered, skipped), new Color(124, 58, 237)));

        // Progress threshold gauge
        JPanel progressCard = new JPanel(new BorderLayout(10, 0));
        progressCard.setBackground(Color.WHITE);
        progressCard.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(8, 14, 8, 14)
        ));

        JLabel progressLabel = new JLabel("Performance Gauge:");
        progressLabel.setFont(AppConstants.FONT_SMALL);
        progressLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        progressBar = new JProgressBar(0, 100);
        int percentInt = (int) Math.round(percentage);
        progressBar.setValue(percentInt);
        progressBar.setStringPainted(true);
        progressBar.setString(String.format("%.1f%% Scored", percentage));
        progressBar.setFont(new Font("Segoe UI", Font.BOLD, 11));
        progressBar.setForeground(passed ? AppConstants.COLOR_SUCCESS : AppConstants.COLOR_DANGER);
        progressBar.setBackground(new Color(241, 245, 249));
        progressBar.setPreferredSize(new Dimension(320, 18));

        progressCard.add(progressLabel, BorderLayout.WEST);
        progressCard.add(progressBar, BorderLayout.CENTER);

        summaryWrapper.add(headerPanel, BorderLayout.NORTH);
        summaryWrapper.add(metricsBar, BorderLayout.CENTER);
        summaryWrapper.add(progressCard, BorderLayout.SOUTH);
        mainPanel.add(summaryWrapper, BorderLayout.NORTH);

        // 3. Question Review Table Panel
        JPanel reviewPanel = new JPanel(new BorderLayout(0, 8));
        reviewPanel.setBackground(Color.WHITE);
        reviewPanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(14, 14, 14, 14)
        ));

        // Filtering & Search Toolbar
        JPanel toolbar = new JPanel(new BorderLayout(10, 0));
        toolbar.setOpaque(false);

        JPanel leftFilters = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftFilters.setOpaque(false);

        JLabel filterLbl = new JLabel("Filter:");
        filterLbl.setFont(AppConstants.FONT_BODY_BOLD);

        filterComboBox = new JComboBox<>(new String[]{
                "All Questions",
                "✔ Correct Only",
                "✘ Incorrect Only",
                "○ Skipped Only"
        });
        filterComboBox.setFont(AppConstants.FONT_BODY);
        filterComboBox.setBackground(Color.WHITE);
        filterComboBox.addActionListener(e -> applyFilter());

        JLabel searchLbl = new JLabel("Search:");
        searchLbl.setFont(AppConstants.FONT_BODY_BOLD);

        searchField = new JTextField(14);
        searchField.setFont(AppConstants.FONT_BODY);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override
            public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override
            public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });

        inspectBtn = new JButton("🔍 Inspect Question");
        inspectBtn.setFont(AppConstants.FONT_BODY_BOLD);
        inspectBtn.setForeground(AppConstants.COLOR_PRIMARY);
        inspectBtn.setBackground(new Color(239, 246, 255));
        inspectBtn.setFocusPainted(false);
        inspectBtn.setEnabled(false);
        inspectBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        inspectBtn.addActionListener(e -> inspectSelectedQuestion());

        leftFilters.add(filterLbl);
        leftFilters.add(filterComboBox);
        leftFilters.add(searchLbl);
        leftFilters.add(searchField);
        leftFilters.add(inspectBtn);

        toolbar.add(leftFilters, BorderLayout.WEST);
        reviewPanel.add(toolbar, BorderLayout.NORTH);

        // Review Table
        String[] cols = {"Q#", "Question Statement", "Candidate Answer", "Correct Answer", "Outcome", "Points"};
        model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };

        table = new JTable(model);
        table.setRowHeight(30);
        table.setFont(AppConstants.FONT_BODY);
        table.getTableHeader().setFont(AppConstants.FONT_BODY_BOLD);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        table.getColumnModel().getColumn(0).setPreferredWidth(45);
        table.getColumnModel().getColumn(1).setPreferredWidth(380);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(120);
        table.getColumnModel().getColumn(4).setPreferredWidth(100);
        table.getColumnModel().getColumn(5).setPreferredWidth(70);

        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(0).setCellRenderer(center);
        table.getColumnModel().getColumn(2).setCellRenderer(center);
        table.getColumnModel().getColumn(3).setCellRenderer(center);
        table.getColumnModel().getColumn(5).setCellRenderer(center);

        // Outcome column colored renderer
        table.getColumnModel().getColumn(4).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(JLabel.CENTER);
                setFont(new Font("Segoe UI", Font.BOLD, 12));
                String text = value != null ? value.toString() : "";
                if (text.contains("Correct")) {
                    setForeground(new Color(5, 150, 105)); // Green
                } else if (text.contains("Incorrect")) {
                    setForeground(new Color(220, 38, 38)); // Red
                } else {
                    setForeground(new Color(107, 114, 128)); // Gray
                }
                return c;
            }
        });

        // Row Selection listener for Inspect button
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                inspectBtn.setEnabled(table.getSelectedRow() != -1);
            }
        });

        // Double-click row listener to inspect question
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.getSelectedRow() != -1) {
                    inspectSelectedQuestion();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(new LineBorder(AppConstants.COLOR_BORDER, 1));
        reviewPanel.add(scroll, BorderLayout.CENTER);

        // Status footer
        JPanel tableFooter = new JPanel(new BorderLayout());
        tableFooter.setOpaque(false);
        tableFooter.setBorder(new EmptyBorder(4, 2, 0, 2));

        filterStatusLabel = new JLabel("Showing 0 of 0 questions");
        filterStatusLabel.setFont(AppConstants.FONT_SMALL);
        filterStatusLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        JLabel tipLabel = new JLabel("💡 Tip: Select a question and click 'Inspect Question' to review choices & rationale.");
        tipLabel.setFont(AppConstants.FONT_SMALL);
        tipLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        tableFooter.add(filterStatusLabel, BorderLayout.WEST);
        tableFooter.add(tipLabel, BorderLayout.EAST);
        reviewPanel.add(tableFooter, BorderLayout.SOUTH);

        mainPanel.add(reviewPanel, BorderLayout.CENTER);

        // 4. Bottom Action Bar
        JPanel bottomBar = new JPanel(new BorderLayout());
        bottomBar.setOpaque(false);

        JButton summaryBtn = new JButton("📄 View Certified Scorecard");
        summaryBtn.setFont(AppConstants.FONT_BODY);
        summaryBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        summaryBtn.addActionListener(e -> showAttemptSummaryDialog());

        JButton closeBtn = new JButton("Close Report");
        closeBtn.setFont(AppConstants.FONT_BODY_BOLD);
        closeBtn.setForeground(Color.WHITE);
        closeBtn.setBackground(AppConstants.COLOR_PRIMARY);
        closeBtn.setFocusPainted(false);
        closeBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        closeBtn.addActionListener(e -> dispose());

        bottomBar.add(summaryBtn, BorderLayout.WEST);
        bottomBar.add(closeBtn, BorderLayout.EAST);
        mainPanel.add(bottomBar, BorderLayout.SOUTH);

        getContentPane().add(mainPanel);
    }

    private JPanel createMiniCard(String title, String val, Color accentColor) {
        JPanel p = new JPanel(new GridLayout(2, 1, 0, 3));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));

        JLabel tLbl = new JLabel(title);
        tLbl.setFont(AppConstants.FONT_SMALL);
        tLbl.setForeground(AppConstants.COLOR_TEXT_MUTED);

        JLabel vLbl = new JLabel(val);
        vLbl.setFont(new Font("Segoe UI", Font.BOLD, 15));
        vLbl.setForeground(accentColor);

        p.add(tLbl);
        p.add(vLbl);
        return p;
    }

    /**
     * Filters question breakdown rows dynamically based on outcome and search terms.
     */
    public void applyFilter() {
        if (model == null) return;

        model.setRowCount(0);
        displayedQuestionIndices.clear();

        if (questions == null || questions.isEmpty()) {
            if (filterStatusLabel != null) filterStatusLabel.setText("Showing 0 of 0 questions");
            if (inspectBtn != null) inspectBtn.setEnabled(false);
            return;
        }

        String filterSelection = filterComboBox != null && filterComboBox.getSelectedItem() != null
                ? filterComboBox.getSelectedItem().toString()
                : "All Questions";
        String query = searchField != null ? searchField.getText().trim().toLowerCase() : "";

        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            String choice = answers != null ? answers.get(q.getQuestionId()) : null;
            boolean answered = (choice != null && !choice.trim().isEmpty());
            boolean correct = answered && choice.equalsIgnoreCase(q.getCorrectOption());

            // 1. Outcome filter
            boolean matchesOutcome = true;
            if (filterSelection.contains("Correct") && !filterSelection.contains("Incorrect") && !filterSelection.contains("All")) {
                matchesOutcome = answered && correct;
            } else if (filterSelection.contains("Incorrect")) {
                matchesOutcome = answered && !correct;
            } else if (filterSelection.contains("Skipped")) {
                matchesOutcome = !answered;
            }

            if (!matchesOutcome) continue;

            // 2. Keyword search filter
            if (!query.isEmpty()) {
                boolean textMatch = q.getQuestionText() != null && q.getQuestionText().toLowerCase().contains(query);
                boolean subjectMatch = q.getSubject() != null && q.getSubject().toLowerCase().contains(query);
                boolean optAMatch = q.getOptionA() != null && q.getOptionA().toLowerCase().contains(query);
                boolean optBMatch = q.getOptionB() != null && q.getOptionB().toLowerCase().contains(query);
                boolean optCMatch = q.getOptionC() != null && q.getOptionC().toLowerCase().contains(query);
                boolean optDMatch = q.getOptionD() != null && q.getOptionD().toLowerCase().contains(query);
                if (!textMatch && !subjectMatch && !optAMatch && !optBMatch && !optCMatch && !optDMatch) {
                    continue;
                }
            }

            String outcome = !answered ? "○ Skipped" : (correct ? "✔ Correct" : "✘ Incorrect");
            String points = correct ? String.format("+%.1f", q.getMarks()) : "0.0";

            displayedQuestionIndices.add(i);
            model.addRow(new Object[]{
                    i + 1,
                    q.getQuestionText(),
                    answered ? "Option " + choice : "None (Skipped)",
                    "Option " + q.getCorrectOption(),
                    outcome,
                    points
            });
        }

        if (filterStatusLabel != null) {
            filterStatusLabel.setText(String.format("Showing %d of %d questions (Filter: %s)",
                    model.getRowCount(), questions.size(), filterSelection));
        }

        if (inspectBtn != null) {
            inspectBtn.setEnabled(table.getSelectedRow() != -1);
        }
    }

    /**
     * Inspects the currently selected question in the review table.
     */
    public void inspectSelectedQuestion() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a question from the table to inspect.", "Selection Required", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        showQuestionInspectionDialog(selectedRow);
    }

    /**
     * Generates formatted textual representation of question inspection details.
     */
    public String getQuestionInspectionDetails(int displayRowIndex) {
        if (displayRowIndex < 0 || displayRowIndex >= displayedQuestionIndices.size()) {
            return "No question available at specified row.";
        }
        int qIdx = displayedQuestionIndices.get(displayRowIndex);
        if (qIdx < 0 || qIdx >= questions.size()) {
            return "Question data unavailable.";
        }
        Question q = questions.get(qIdx);
        String choice = answers != null ? answers.get(q.getQuestionId()) : null;
        boolean answered = (choice != null && !choice.trim().isEmpty());
        boolean isCorrect = answered && choice.equalsIgnoreCase(q.getCorrectOption());

        StringBuilder sb = new StringBuilder();
        sb.append("Question #").append(qIdx + 1).append(" (Subject: ").append(q.getSubject() != null ? q.getSubject() : "General").append(")\n");
        sb.append("Statement: ").append(q.getQuestionText()).append("\n\n");
        sb.append("Option A: ").append(q.getOptionA()).append("\n");
        sb.append("Option B: ").append(q.getOptionB()).append("\n");
        sb.append("Option C: ").append(q.getOptionC()).append("\n");
        sb.append("Option D: ").append(q.getOptionD()).append("\n\n");

        sb.append("Candidate Selection: ").append(answered ? "Option " + choice : "Skipped (Unanswered)").append("\n");
        sb.append("Correct Answer: Option ").append(q.getCorrectOption()).append("\n");
        sb.append("Outcome: ").append(!answered ? "Skipped (0.0 marks)" : (isCorrect ? "Correct (+" + q.getMarks() + " marks)" : "Incorrect (0.0 marks)")).append("\n");
        sb.append("Rationale: ").append(getRationaleText(q, choice, isCorrect)).append("\n");
        return sb.toString();
    }

    private String getRationaleText(Question q, String choice, boolean isCorrect) {
        String correct = q.getCorrectOption();
        if (isCorrect) {
            return String.format("Accurate! Option %s is the authoritative answer for '%s'. Full credit awarded (+%.1f pts).",
                    correct, q.getSubject() != null ? q.getSubject() : "this topic", q.getMarks());
        } else if (choice == null || choice.trim().isEmpty()) {
            return String.format("Question was skipped. The correct answer is Option %s. Review this concept in your study materials.",
                    correct);
        } else {
            return String.format("Incorrect selection. You chose Option %s, but the correct answer is Option %s. Review %s principles.",
                    choice, correct, q.getSubject() != null ? q.getSubject() : "relevant");
        }
    }

    /**
     * Opens modal dialog displaying deep question inspection, option choices, and rationale.
     */
    public void showQuestionInspectionDialog(int displayRowIndex) {
        if (displayRowIndex < 0 || displayRowIndex >= displayedQuestionIndices.size()) {
            return;
        }

        JDialog dialog = new JDialog(this, "Question Review & Conceptual Rationale", true);
        dialog.setSize(680, 560);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel mainPane = new JPanel(new BorderLayout(0, 14));
        mainPane.setBackground(AppConstants.COLOR_BACKGROUND);
        mainPane.setBorder(new EmptyBorder(18, 20, 18, 20));

        final int[] currentDisplayRow = new int[]{displayRowIndex};

        JPanel headerPanel = new JPanel(new BorderLayout(10, 0));
        headerPanel.setOpaque(false);

        JLabel dialogTitle = new JLabel("Question Performance Review");
        dialogTitle.setFont(AppConstants.FONT_HEADER);
        dialogTitle.setForeground(AppConstants.COLOR_PRIMARY);

        JLabel statusPill = new JLabel("", JLabel.CENTER);
        statusPill.setFont(new Font("Segoe UI", Font.BOLD, 12));
        statusPill.setOpaque(true);
        statusPill.setBorder(new EmptyBorder(4, 12, 4, 12));

        headerPanel.add(dialogTitle, BorderLayout.WEST);
        headerPanel.add(statusPill, BorderLayout.EAST);

        JTextArea statementArea = new JTextArea();
        statementArea.setFont(new Font("Segoe UI", Font.BOLD, 14));
        statementArea.setWrapStyleWord(true);
        statementArea.setLineWrap(true);
        statementArea.setEditable(false);
        statementArea.setOpaque(false);
        statementArea.setBorder(new EmptyBorder(8, 8, 8, 8));

        JPanel optionsContainer = new JPanel(new GridLayout(4, 1, 0, 8));
        optionsContainer.setOpaque(false);

        JLabel[] optLabels = new JLabel[4];
        for (int i = 0; i < 4; i++) {
            optLabels[i] = new JLabel();
            optLabels[i].setFont(AppConstants.FONT_BODY);
            optLabels[i].setOpaque(true);
            optLabels[i].setBorder(BorderFactory.createCompoundBorder(
                    new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                    new EmptyBorder(8, 12, 8, 12)
            ));
            optionsContainer.add(optLabels[i]);
        }

        JPanel rationaleCard = new JPanel(new BorderLayout(0, 6));
        rationaleCard.setBackground(Color.WHITE);
        rationaleCard.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                new EmptyBorder(10, 12, 10, 12)
        ));

        JLabel rationaleHeading = new JLabel("💡 Conceptual Rationale & Analysis");
        rationaleHeading.setFont(AppConstants.FONT_BODY_BOLD);
        rationaleHeading.setForeground(AppConstants.COLOR_PRIMARY);

        JTextArea rationaleText = new JTextArea();
        rationaleText.setFont(AppConstants.FONT_BODY);
        rationaleText.setLineWrap(true);
        rationaleText.setWrapStyleWord(true);
        rationaleText.setEditable(false);
        rationaleText.setOpaque(false);

        rationaleCard.add(rationaleHeading, BorderLayout.NORTH);
        rationaleCard.add(rationaleText, BorderLayout.CENTER);

        JPanel detailsStack = new JPanel(new BorderLayout(0, 12));
        detailsStack.setOpaque(false);
        detailsStack.add(statementArea, BorderLayout.NORTH);
        detailsStack.add(optionsContainer, BorderLayout.CENTER);
        detailsStack.add(rationaleCard, BorderLayout.SOUTH);

        JScrollPane scrollPane = new JScrollPane(detailsStack);
        scrollPane.setBorder(null);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);

        // Bottom Navigation Bar
        JPanel bottomNav = new JPanel(new BorderLayout());
        bottomNav.setOpaque(false);

        JPanel leftNav = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftNav.setOpaque(false);
        JButton prevBtn = new JButton("← Previous");
        prevBtn.setFont(AppConstants.FONT_BODY);
        prevBtn.setFocusPainted(false);

        JButton nextBtn = new JButton("Next →");
        nextBtn.setFont(AppConstants.FONT_BODY);
        nextBtn.setFocusPainted(false);

        leftNav.add(prevBtn);
        leftNav.add(nextBtn);

        JButton closeBtn = new JButton("Close Review");
        closeBtn.setFont(AppConstants.FONT_BODY_BOLD);
        closeBtn.setForeground(Color.WHITE);
        closeBtn.setBackground(AppConstants.COLOR_PRIMARY);
        closeBtn.setFocusPainted(false);
        closeBtn.addActionListener(e -> dialog.dispose());

        bottomNav.add(leftNav, BorderLayout.WEST);
        bottomNav.add(closeBtn, BorderLayout.EAST);

        Runnable refreshView = () -> {
            int row = currentDisplayRow[0];
            int qIdx = displayedQuestionIndices.get(row);
            Question q = questions.get(qIdx);
            String choice = answers != null ? answers.get(q.getQuestionId()) : null;
            boolean answered = (choice != null && !choice.trim().isEmpty());
            boolean isCorrect = answered && choice.equalsIgnoreCase(q.getCorrectOption());

            dialogTitle.setText(String.format("Question #%d of %d (Subject: %s)",
                    qIdx + 1, questions.size(), q.getSubject() != null ? q.getSubject() : "General"));
            statementArea.setText(q.getQuestionText());

            if (!answered) {
                statusPill.setText("○ SKIPPED (0.0 pts)");
                statusPill.setBackground(new Color(243, 244, 246));
                statusPill.setForeground(new Color(107, 114, 128));
                rationaleHeading.setText("💡 Review & Analysis");
                rationaleText.setText(getRationaleText(q, choice, isCorrect));
            } else if (isCorrect) {
                statusPill.setText(String.format("✔ CORRECT (+%.1f pts)", q.getMarks()));
                statusPill.setBackground(new Color(236, 253, 245));
                statusPill.setForeground(new Color(6, 95, 70));
                rationaleHeading.setText("💡 Correct Solution Rationale");
                rationaleText.setText(getRationaleText(q, choice, isCorrect));
            } else {
                statusPill.setText("✘ INCORRECT (0.0 pts)");
                statusPill.setBackground(new Color(254, 242, 242));
                statusPill.setForeground(new Color(153, 27, 27));
                rationaleHeading.setText("💡 Error Diagnostics & Rationale");
                rationaleText.setText(getRationaleText(q, choice, isCorrect));
            }

            String[] optLetters = {"A", "B", "C", "D"};
            String[] optTexts = {q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()};

            for (int i = 0; i < 4; i++) {
                String letter = optLetters[i];
                String text = optTexts[i];
                boolean isUser = answered && letter.equalsIgnoreCase(choice);
                boolean isKey = letter.equalsIgnoreCase(q.getCorrectOption());

                StringBuilder badge = new StringBuilder();
                if (isUser) badge.append(" [👉 Your Choice]");
                if (isKey) badge.append(" [✔ Correct Answer]");

                optLabels[i].setText(String.format("<html><b>Option %s:</b> %s <font color='%s'><b>%s</b></font></html>",
                        letter, text != null ? text : "",
                        isKey ? "#059669" : (isUser ? (isCorrect ? "#059669" : "#DC2626") : "#4B5563"),
                        badge.toString()));

                if (isKey) {
                    optLabels[i].setBackground(new Color(236, 253, 245));
                    optLabels[i].setBorder(BorderFactory.createCompoundBorder(
                            new LineBorder(new Color(16, 185, 129), 2, true),
                            new EmptyBorder(8, 12, 8, 12)
                    ));
                } else if (isUser && !isCorrect) {
                    optLabels[i].setBackground(new Color(254, 242, 242));
                    optLabels[i].setBorder(BorderFactory.createCompoundBorder(
                            new LineBorder(new Color(239, 68, 68), 2, true),
                            new EmptyBorder(8, 12, 8, 12)
                    ));
                } else {
                    optLabels[i].setBackground(Color.WHITE);
                    optLabels[i].setBorder(BorderFactory.createCompoundBorder(
                            new LineBorder(AppConstants.COLOR_BORDER, 1, true),
                            new EmptyBorder(8, 12, 8, 12)
                    ));
                }
            }

            prevBtn.setEnabled(row > 0);
            nextBtn.setEnabled(row < displayedQuestionIndices.size() - 1);
        };

        prevBtn.addActionListener(e -> {
            if (currentDisplayRow[0] > 0) {
                currentDisplayRow[0]--;
                refreshView.run();
            }
        });

        nextBtn.addActionListener(e -> {
            if (currentDisplayRow[0] < displayedQuestionIndices.size() - 1) {
                currentDisplayRow[0]++;
                refreshView.run();
            }
        });

        refreshView.run();

        mainPane.add(headerPanel, BorderLayout.NORTH);
        mainPane.add(scrollPane, BorderLayout.CENTER);
        mainPane.add(bottomNav, BorderLayout.SOUTH);

        dialog.add(mainPane);
        dialog.setVisible(true);
    }

    public void showAttemptSummaryDialog() {
        if (result == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("═════════════════════════════════════════════\n");
        sb.append("        CERTIFIED ATTEMPT SCORECARD REPORT       \n");
        sb.append("═════════════════════════════════════════════\n\n");
        sb.append("• Assessment:       ").append(result.getExamTitle() != null ? result.getExamTitle() : "Assessment #" + result.getExamId()).append("\n");
        sb.append("• Attempt ID:       #").append(result.getAttemptId()).append("\n");
        sb.append("• Candidate:        ").append(result.getStudentName() != null ? result.getStudentName() : "Candidate").append("\n");
        sb.append("• Final Outcome:    ").append(result.isPassed() ? "PASSED" : "FAILED").append("\n");
        sb.append(String.format("• Marks Scored:     %.1f / %.1f pts\n", result.getScore(), result.getTotalMarks()));
        sb.append(String.format("• Percentage:       %.1f%%\n", result.getPercentage()));
        sb.append(String.format("• Correct MCQs:     %d\n", result.getCorrectCount()));
        sb.append(String.format("• Incorrect MCQs:   %d\n", result.getIncorrectCount()));
        int ans = result.getAnsweredCount();
        int total = result.getTotalQuestions();
        sb.append(String.format("• Skipped MCQs:     %d\n\n", Math.max(0, total - ans)));
        sb.append("═════════════════════════════════════════════\n");
        sb.append("Certified record stored in system database.\n");

        JOptionPane.showMessageDialog(this, sb.toString(), "Attempt Performance Summary", JOptionPane.INFORMATION_MESSAGE);
    }

    public JTable getTable() {
        return table;
    }

    public DefaultTableModel getTableModel() {
        return model;
    }

    public JComboBox<String> getFilterComboBox() {
        return filterComboBox;
    }

    public JTextField getSearchField() {
        return searchField;
    }

    public JLabel getFilterStatusLabel() {
        return filterStatusLabel;
    }

    public JButton getInspectBtn() {
        return inspectBtn;
    }

    public JProgressBar getProgressBar() {
        return progressBar;
    }

    public ExamResult getResult() {
        return result;
    }

    public List<Question> getQuestions() {
        return Collections.unmodifiableList(questions);
    }

    public Map<Integer, String> getAnswers() {
        return Collections.unmodifiableMap(answers);
    }

    public List<Integer> getDisplayedQuestionIndices() {
        return Collections.unmodifiableList(displayedQuestionIndices);
    }
}
