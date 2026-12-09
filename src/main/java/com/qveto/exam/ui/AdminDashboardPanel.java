package com.qveto.exam.ui;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Question;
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
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Administrator Dashboard Panel (Week 1 Application Shell & Week 4 Admin Analytics).
 * Provides overview metrics, exam management listings, question bank preview,
 * multi-filter candidate score analytics, breakdown inspection, and CSV export.
 */
public class AdminDashboardPanel extends JPanel {

    private final MainFrame mainFrame;
    private final AuthService authService;
    private final ExamService examService;

    private JLabel adminNameLabel;
    private JLabel totalExamsLabel;
    private JLabel totalQuestionsLabel;
    private JLabel completionRateLabel;
    private JTable examsTable;
    private DefaultTableModel examsTableModel;
    private JTextField examTitleSearchField;
    private JComboBox<String> examStatusFilterCombo;
    private final List<Exam> allConfiguredExams = new ArrayList<>();

    private JTable questionsTable;
    private DefaultTableModel questionsTableModel;
    private JComboBox<String> questionSubjectFilterCombo;
    private JTextField questionSearchField;
    private JLabel questionCountLabel;
    private final List<Question> allBankQuestions = new ArrayList<>();

    // Results & Analytics Management (Day 22)
    private JTable resultsTable;
    private DefaultTableModel resultsTableModel;
    private UIStyleHelper.TableEmptyStateContainer examsTableContainer;
    private UIStyleHelper.TableEmptyStateContainer questionsTableContainer;
    private UIStyleHelper.TableEmptyStateContainer resultsTableContainer;
    private final List<ExamResult> allCandidateResults = new ArrayList<>();
    private final List<ExamResult> filteredCandidateResults = new ArrayList<>();

    private JComboBox<String> examFilterCombo;
    private JComboBox<String> outcomeFilterCombo;
    private JComboBox<String> scoreRangeCombo;
    private JTextField candidateSearchField;
    private JButton exportBtn;
    private JButton resetFiltersBtn;
    private JLabel resultsCountLabel;

    // Live Analytics KPI Labels
    private JLabel filteredCountLabel;
    private JLabel avgPercentageLabel;
    private JLabel filteredPassRateLabel;
    private JLabel highestScoreLabel;

    public AdminDashboardPanel(MainFrame mainFrame, AuthService authService, ExamService examService) {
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
        topBar.setBackground(AppConstants.COLOR_PRIMARY);
        topBar.setBorder(new EmptyBorder(14, 24, 14, 24));

        JLabel brandLabel = new JLabel("Qveto Admin Portal — Online Examination Management");
        brandLabel.setFont(AppConstants.FONT_HEADER);
        brandLabel.setForeground(Color.WHITE);

        JPanel rightTopPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightTopPanel.setOpaque(false);

        adminNameLabel = new JLabel("Admin: System Administrator");
        adminNameLabel.setFont(AppConstants.FONT_BODY_BOLD);
        adminNameLabel.setForeground(Color.WHITE);

        JButton profileBtn = new JButton("👤 My Profile");
        UIStyleHelper.styleTintedButton(profileBtn, Color.WHITE, AppConstants.COLOR_PRIMARY, new Color(219, 234, 254));
        profileBtn.setFont(AppConstants.FONT_SMALL);
        profileBtn.addActionListener(e -> new UserProfileDialog(mainFrame, authService, this::refreshData).setVisible(true));

        JButton logoutBtn = new JButton("Sign Out");
        UIStyleHelper.styleTintedButton(logoutBtn, Color.WHITE, AppConstants.COLOR_PRIMARY, new Color(219, 234, 254));
        logoutBtn.setFont(AppConstants.FONT_SMALL);
        logoutBtn.addActionListener(e -> mainFrame.handleLogout());

        rightTopPanel.add(adminNameLabel);
        rightTopPanel.add(profileBtn);
        rightTopPanel.add(logoutBtn);

        topBar.add(brandLabel, BorderLayout.WEST);
        topBar.add(rightTopPanel, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // Main Content Panel
        JPanel contentPanel = new JPanel(new BorderLayout(0, 16));
        contentPanel.setBackground(AppConstants.COLOR_BACKGROUND);
        contentPanel.setBorder(new EmptyBorder(20, 24, 20, 24));

        // Metric Cards Header
        JPanel metricsPanel = new JPanel(new GridLayout(1, 3, 16, 0));
        metricsPanel.setOpaque(false);

        totalExamsLabel = new JLabel("2", JLabel.CENTER);
        totalQuestionsLabel = new JLabel("10", JLabel.CENTER);
        completionRateLabel = new JLabel("100%", JLabel.CENTER);

        metricsPanel.add(createMetricCard("Configured Exams", totalExamsLabel, new Color(30, 64, 175)));
        metricsPanel.add(createMetricCard("Question Bank Items", totalQuestionsLabel, new Color(13, 148, 136)));
        metricsPanel.add(createMetricCard("System Pass Rate", completionRateLabel, new Color(16, 185, 129)));

        contentPanel.add(metricsPanel, BorderLayout.NORTH);

        // Tabbed Workspaces
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(AppConstants.FONT_SUBHEADER);

        // Tab 1: Exams Table
        String[] examCols = {"ID", "Exam Title", "Duration (mins)", "Questions", "Total Marks", "Pass %", "Status"};
        examsTableModel = new DefaultTableModel(examCols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        examsTable = new JTable(examsTableModel);
        UIStyleHelper.applyModernTableStyling(examsTable);
        UIStyleHelper.ZebraTableCellRenderer examCenterRenderer = new UIStyleHelper.ZebraTableCellRenderer(JLabel.CENTER);
        examsTable.getColumnModel().getColumn(0).setCellRenderer(examCenterRenderer);
        examsTable.getColumnModel().getColumn(2).setCellRenderer(examCenterRenderer);
        examsTable.getColumnModel().getColumn(3).setCellRenderer(examCenterRenderer);
        examsTable.getColumnModel().getColumn(4).setCellRenderer(examCenterRenderer);
        examsTable.getColumnModel().getColumn(5).setCellRenderer(examCenterRenderer);
        examsTable.getColumnModel().getColumn(6).setCellRenderer(new UIStyleHelper.StatusBadgeCellRenderer());

        examsTableContainer = new UIStyleHelper.TableEmptyStateContainer(
                examsTable,
                "📝",
                "No Examination Papers Configured",
                "Click '+ Create New Exam' above to author and publish your first assessment."
        );

        JPanel examTab = new JPanel(new BorderLayout(0, 12));
        examTab.setBackground(Color.WHITE);
        examTab.setBorder(UIStyleHelper.createRoundedCardBorder(14, 14));

        JPanel examHeaderPanel = new JPanel(new BorderLayout());
        examHeaderPanel.setOpaque(false);

        JLabel examTabHeader = new JLabel("Manage Published & Draft Examination Papers");
        examTabHeader.setFont(AppConstants.FONT_HEADER);
        examTabHeader.setForeground(AppConstants.COLOR_PRIMARY);

        JPanel examActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        examActions.setOpaque(false);

        JButton createExamBtn = new JButton("+ Create New Exam");
        UIStyleHelper.stylePrimaryButton(createExamBtn, AppConstants.COLOR_PRIMARY);
        createExamBtn.addActionListener(e -> new CreateExamDialog(mainFrame, examService, this::refreshData).setVisible(true));

        JButton toggleExamBtn = new JButton("Toggle Status");
        UIStyleHelper.styleSecondaryButton(toggleExamBtn);
        toggleExamBtn.setFont(AppConstants.FONT_BODY);
        toggleExamBtn.addActionListener(e -> {
            int row = examsTable.getSelectedRow();
            if (row == -1) {
                JOptionPane.showMessageDialog(this, "Please select an exam from the table to toggle its status.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int examId = (Integer) examsTableModel.getValueAt(row, 0);
            examService.toggleExamStatus(examId);
            refreshData();
        });

        JButton refreshExamsBtn = new JButton("🔄 Refresh");
        UIStyleHelper.styleSecondaryButton(refreshExamsBtn);
        refreshExamsBtn.setFont(AppConstants.FONT_BODY);
        refreshExamsBtn.addActionListener(e -> refreshData());

        examActions.add(createExamBtn);
        examActions.add(toggleExamBtn);
        examActions.add(refreshExamsBtn);

        examHeaderPanel.add(examTabHeader, BorderLayout.WEST);
        examHeaderPanel.add(examActions, BorderLayout.EAST);

        // Exam Filter Bar
        JPanel examFilterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        examFilterBar.setBackground(new Color(248, 250, 252));
        examFilterBar.setBorder(UIStyleHelper.createRoundedCardBorder(AppConstants.COLOR_BORDER, UIStyleHelper.DEFAULT_INPUT_RADIUS, 6, 10));

        JLabel examSearchLbl = new JLabel("Search Title:");
        examSearchLbl.setFont(AppConstants.FONT_SMALL);
        examTitleSearchField = new JTextField(16);
        examTitleSearchField.setFont(AppConstants.FONT_SMALL);
        examTitleSearchField.setBorder(UIStyleHelper.createRoundedInputBorder());
        examTitleSearchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filterAdminExams(); }
            @Override public void removeUpdate(DocumentEvent e) { filterAdminExams(); }
            @Override public void changedUpdate(DocumentEvent e) { filterAdminExams(); }
        });

        JLabel examStatusLbl = new JLabel("Status:");
        examStatusLbl.setFont(AppConstants.FONT_SMALL);
        examStatusFilterCombo = new JComboBox<>(new String[]{"All Statuses", "Active", "Inactive"});
        examStatusFilterCombo.setFont(AppConstants.FONT_SMALL);
        examStatusFilterCombo.setBackground(Color.WHITE);
        examStatusFilterCombo.addActionListener(e -> filterAdminExams());

        examFilterBar.add(examSearchLbl);
        examFilterBar.add(examTitleSearchField);
        examFilterBar.add(examStatusLbl);
        examFilterBar.add(examStatusFilterCombo);

        JPanel examTopStack = new JPanel(new BorderLayout(0, 8));
        examTopStack.setOpaque(false);
        examTopStack.add(examHeaderPanel, BorderLayout.NORTH);
        examTopStack.add(examFilterBar, BorderLayout.SOUTH);

        examTab.add(examTopStack, BorderLayout.NORTH);
        examTab.add(examsTableContainer, BorderLayout.CENTER);

        // Tab 2: Question Bank Table
        String[] questionCols = {"ID", "Subject", "Question Text", "Correct Option", "Marks"};
        questionsTableModel = new DefaultTableModel(questionCols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        questionsTable = new JTable(questionsTableModel);
        UIStyleHelper.applyModernTableStyling(questionsTable);
        UIStyleHelper.ZebraTableCellRenderer qCenterRenderer = new UIStyleHelper.ZebraTableCellRenderer(JLabel.CENTER);
        questionsTable.getColumnModel().getColumn(0).setCellRenderer(qCenterRenderer);
        questionsTable.getColumnModel().getColumn(3).setCellRenderer(qCenterRenderer);
        questionsTable.getColumnModel().getColumn(4).setCellRenderer(qCenterRenderer);

        questionsTableContainer = new UIStyleHelper.TableEmptyStateContainer(
                questionsTable,
                "🗂️",
                "Question Bank is Empty",
                "Add multiple-choice questions to reuse across timed examination assessments."
        );

        JPanel questionTab = new JPanel(new BorderLayout(0, 12));
        questionTab.setBackground(Color.WHITE);
        questionTab.setBorder(UIStyleHelper.createRoundedCardBorder(14, 14));

        JPanel questionHeaderPanel = new JPanel(new BorderLayout());
        questionHeaderPanel.setOpaque(false);

        JLabel questionTabHeader = new JLabel("Central Reusable Question Bank (Cross-Exam Repository)");
        questionTabHeader.setFont(AppConstants.FONT_HEADER);
        questionTabHeader.setForeground(AppConstants.COLOR_SECONDARY);

        JPanel questionActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        questionActions.setOpaque(false);

        JButton addQuestionBtn = new JButton("+ Add Question to Bank");
        UIStyleHelper.stylePrimaryButton(addQuestionBtn, AppConstants.COLOR_SECONDARY);
        addQuestionBtn.addActionListener(e -> new AddQuestionDialog(mainFrame, examService, this::refreshData).setVisible(true));

        JButton refreshQuestionsBtn = new JButton("🔄 Refresh");
        UIStyleHelper.styleSecondaryButton(refreshQuestionsBtn);
        refreshQuestionsBtn.setFont(AppConstants.FONT_BODY);
        refreshQuestionsBtn.addActionListener(e -> refreshData());

        questionActions.add(addQuestionBtn);
        questionActions.add(refreshQuestionsBtn);

        questionHeaderPanel.add(questionTabHeader, BorderLayout.WEST);
        questionHeaderPanel.add(questionActions, BorderLayout.EAST);

        // Question Bank Filter Bar
        JPanel qFilterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        qFilterBar.setBackground(new Color(248, 250, 252));
        qFilterBar.setBorder(UIStyleHelper.createRoundedCardBorder(AppConstants.COLOR_BORDER, UIStyleHelper.DEFAULT_INPUT_RADIUS, 6, 10));

        JLabel subjLbl = new JLabel("Subject:");
        subjLbl.setFont(AppConstants.FONT_SMALL);
        questionSubjectFilterCombo = new JComboBox<>(new String[]{"All Subjects"});
        questionSubjectFilterCombo.setFont(AppConstants.FONT_SMALL);
        questionSubjectFilterCombo.setBackground(Color.WHITE);
        questionSubjectFilterCombo.addActionListener(e -> filterQuestionBank());

        JLabel qSearchLbl = new JLabel("Search Question:");
        qSearchLbl.setFont(AppConstants.FONT_SMALL);
        questionSearchField = new JTextField(16);
        questionSearchField.setFont(AppConstants.FONT_SMALL);
        questionSearchField.setBorder(UIStyleHelper.createRoundedInputBorder());
        questionSearchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filterQuestionBank(); }
            @Override public void removeUpdate(DocumentEvent e) { filterQuestionBank(); }
            @Override public void changedUpdate(DocumentEvent e) { filterQuestionBank(); }
        });

        questionCountLabel = new JLabel("Showing 0 questions");
        questionCountLabel.setFont(AppConstants.FONT_SMALL);
        questionCountLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        qFilterBar.add(subjLbl);
        qFilterBar.add(questionSubjectFilterCombo);
        qFilterBar.add(qSearchLbl);
        qFilterBar.add(questionSearchField);
        qFilterBar.add(questionCountLabel);

        JPanel qTopStack = new JPanel(new BorderLayout(0, 8));
        qTopStack.setOpaque(false);
        qTopStack.add(questionHeaderPanel, BorderLayout.NORTH);
        qTopStack.add(qFilterBar, BorderLayout.SOUTH);

        questionTab.add(qTopStack, BorderLayout.NORTH);
        questionTab.add(questionsTableContainer, BorderLayout.CENTER);

        tabbedPane.addTab("Examination Papers", examTab);
        tabbedPane.addTab("Question Bank", questionTab);
        tabbedPane.addTab("Candidate Results & Reports", createResultsTab());

        contentPanel.add(tabbedPane, BorderLayout.CENTER);
        add(contentPanel, BorderLayout.CENTER);
    }

    private JPanel createResultsTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(Color.WHITE);
        tab.setBorder(UIStyleHelper.createRoundedCardBorder(14, 14));

        // 1. Header & Action Buttons
        JPanel headerBar = new JPanel(new BorderLayout(10, 0));
        headerBar.setOpaque(false);

        JLabel tabTitle = new JLabel("Candidate Submissions & Multi-Filter Score Analytics");
        tabTitle.setFont(AppConstants.FONT_HEADER);
        tabTitle.setForeground(AppConstants.COLOR_PRIMARY);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton viewBreakdownBtn = new JButton("🔍 View Breakdown");
        UIStyleHelper.stylePrimaryButton(viewBreakdownBtn, AppConstants.COLOR_PRIMARY);
        viewBreakdownBtn.addActionListener(e -> openSelectedCandidateBreakdown());

        exportBtn = new JButton("📊 Export CSV Report");
        UIStyleHelper.stylePrimaryButton(exportBtn, new Color(16, 185, 129));
        exportBtn.setToolTipText("Export currently filtered candidate analytics to a CSV spreadsheet");
        exportBtn.addActionListener(e -> exportResultsReport());

        JButton refreshBtn = new JButton("🔄 Refresh");
        UIStyleHelper.styleSecondaryButton(refreshBtn);
        refreshBtn.setFont(AppConstants.FONT_BODY);
        refreshBtn.addActionListener(e -> refreshData());

        actions.add(viewBreakdownBtn);
        actions.add(exportBtn);
        actions.add(refreshBtn);

        headerBar.add(tabTitle, BorderLayout.WEST);
        headerBar.add(actions, BorderLayout.EAST);

        // 2. Live Analytics KPI Deck for Filtered Results
        JPanel analyticsDeck = new JPanel(new GridLayout(1, 4, 12, 0));
        analyticsDeck.setOpaque(false);
        analyticsDeck.setBorder(new EmptyBorder(4, 0, 4, 0));

        filteredCountLabel = new JLabel("0 Submissions", JLabel.CENTER);
        avgPercentageLabel = new JLabel("0.0%", JLabel.CENTER);
        filteredPassRateLabel = new JLabel("0.0%", JLabel.CENTER);
        highestScoreLabel = new JLabel("0.0 / 0.0", JLabel.CENTER);

        analyticsDeck.add(createAnalyticsMiniCard("Filtered Submissions", filteredCountLabel, AppConstants.COLOR_PRIMARY));
        analyticsDeck.add(createAnalyticsMiniCard("Mean Percentage", avgPercentageLabel, AppConstants.COLOR_SECONDARY));
        analyticsDeck.add(createAnalyticsMiniCard("Filtered Pass Rate", filteredPassRateLabel, new Color(16, 185, 129)));
        analyticsDeck.add(createAnalyticsMiniCard("Highest Score", highestScoreLabel, new Color(124, 58, 237)));

        // 3. Multi-Filter & Search Toolbar
        JPanel filterToolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        filterToolbar.setBackground(new Color(248, 250, 252));
        filterToolbar.setBorder(UIStyleHelper.createRoundedCardBorder(AppConstants.COLOR_BORDER, UIStyleHelper.DEFAULT_INPUT_RADIUS, 6, 10));

        JLabel examLbl = new JLabel("Exam:");
        examLbl.setFont(AppConstants.FONT_SMALL);
        examFilterCombo = new JComboBox<>();
        examFilterCombo.setFont(AppConstants.FONT_SMALL);
        examFilterCombo.setBackground(Color.WHITE);
        examFilterCombo.addItem("All Examinations");
        examFilterCombo.addActionListener(e -> applyResultFilters());

        JLabel outcomeLbl = new JLabel("Outcome:");
        outcomeLbl.setFont(AppConstants.FONT_SMALL);
        outcomeFilterCombo = new JComboBox<>(new String[]{
                "All Outcomes",
                "✔ Passed Only",
                "✘ Failed Only"
        });
        outcomeFilterCombo.setFont(AppConstants.FONT_SMALL);
        outcomeFilterCombo.setBackground(Color.WHITE);
        outcomeFilterCombo.addActionListener(e -> applyResultFilters());

        JLabel rangeLbl = new JLabel("Score Bracket:");
        rangeLbl.setFont(AppConstants.FONT_SMALL);
        scoreRangeCombo = new JComboBox<>(new String[]{
                "All Scores",
                "Distinction (80%+)",
                "Merit (50% - 79%)",
                "Needs Attention (<50%)"
        });
        scoreRangeCombo.setFont(AppConstants.FONT_SMALL);
        scoreRangeCombo.setBackground(Color.WHITE);
        scoreRangeCombo.addActionListener(e -> applyResultFilters());

        JLabel searchLbl = new JLabel("Search:");
        searchLbl.setFont(AppConstants.FONT_SMALL);
        candidateSearchField = new JTextField(12);
        candidateSearchField.setFont(AppConstants.FONT_SMALL);
        candidateSearchField.setToolTipText("Search by candidate name, exam title, or result ID");
        candidateSearchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { applyResultFilters(); }
            @Override
            public void removeUpdate(DocumentEvent e) { applyResultFilters(); }
            @Override
            public void changedUpdate(DocumentEvent e) { applyResultFilters(); }
        });

        resetFiltersBtn = new JButton("Reset Filters");
        UIStyleHelper.styleSecondaryButton(resetFiltersBtn);
        resetFiltersBtn.setFont(AppConstants.FONT_SMALL);
        resetFiltersBtn.addActionListener(e -> resetResultFilters());

        filterToolbar.add(examLbl);
        filterToolbar.add(examFilterCombo);
        filterToolbar.add(outcomeLbl);
        filterToolbar.add(outcomeFilterCombo);
        filterToolbar.add(rangeLbl);
        filterToolbar.add(scoreRangeCombo);
        filterToolbar.add(searchLbl);
        filterToolbar.add(candidateSearchField);
        filterToolbar.add(resetFiltersBtn);

        JPanel topStack = new JPanel(new BorderLayout(0, 8));
        topStack.setOpaque(false);
        topStack.add(headerBar, BorderLayout.NORTH);
        topStack.add(analyticsDeck, BorderLayout.CENTER);
        topStack.add(filterToolbar, BorderLayout.SOUTH);

        tab.add(topStack, BorderLayout.NORTH);

        // 4. Results Table
        String[] cols = {"Result ID", "Candidate Name", "Examination Title", "Score", "Max Marks", "Percentage", "Outcome", "Graded At"};
        resultsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        resultsTable = new JTable(resultsTableModel);
        UIStyleHelper.applyModernTableStyling(resultsTable);
        resultsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        UIStyleHelper.ZebraTableCellRenderer center = new UIStyleHelper.ZebraTableCellRenderer(JLabel.CENTER);
        resultsTable.getColumnModel().getColumn(0).setCellRenderer(center);
        resultsTable.getColumnModel().getColumn(3).setCellRenderer(center);
        resultsTable.getColumnModel().getColumn(4).setCellRenderer(center);
        resultsTable.getColumnModel().getColumn(5).setCellRenderer(center);
        resultsTable.getColumnModel().getColumn(7).setCellRenderer(center);
        resultsTable.getColumnModel().getColumn(6).setCellRenderer(new UIStyleHelper.StatusBadgeCellRenderer());

        // Double-click row listener to inspect submission
        resultsTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && resultsTable.getSelectedRow() != -1) {
                    openSelectedCandidateBreakdown();
                }
            }
        });

        resultsTableContainer = new UIStyleHelper.TableEmptyStateContainer(
                resultsTable,
                "📊",
                "No Matching Candidate Submissions",
                "Try clearing active filters or wait for candidates to complete an examination."
        );
        tab.add(resultsTableContainer, BorderLayout.CENTER);

        // 5. Status Footer Bar
        JPanel footerBar = new JPanel(new BorderLayout());
        footerBar.setOpaque(false);
        footerBar.setBorder(new EmptyBorder(6, 2, 0, 2));

        resultsCountLabel = new JLabel("Showing 0 of 0 candidate submissions");
        resultsCountLabel.setFont(AppConstants.FONT_SMALL);
        resultsCountLabel.setForeground(AppConstants.COLOR_TEXT_MUTED);

        JLabel doubleClickTip = new JLabel("💡 Tip: Double-click any row to inspect answers, or click 'Export CSV Report' to download filtered analytics.");
        doubleClickTip.setFont(AppConstants.FONT_SMALL);
        doubleClickTip.setForeground(AppConstants.COLOR_TEXT_MUTED);

        footerBar.add(resultsCountLabel, BorderLayout.WEST);
        footerBar.add(doubleClickTip, BorderLayout.EAST);
        tab.add(footerBar, BorderLayout.SOUTH);

        return tab;
    }

    private JPanel createAnalyticsMiniCard(String title, JLabel valueLabel, Color accentColor) {
        JPanel card = new JPanel(new GridLayout(2, 1, 0, 2));
        card.setBackground(new Color(249, 250, 251));
        card.setBorder(UIStyleHelper.createRoundedCardBorder(AppConstants.COLOR_BORDER, UIStyleHelper.DEFAULT_INPUT_RADIUS, 8, 12));

        JLabel tLbl = new JLabel(title, JLabel.CENTER);
        tLbl.setFont(AppConstants.FONT_SMALL);
        tLbl.setForeground(AppConstants.COLOR_TEXT_MUTED);

        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        valueLabel.setForeground(accentColor);

        card.add(tLbl);
        card.add(valueLabel);
        return card;
    }

    private void openSelectedCandidateBreakdown() {
        int selectedRow = resultsTable.getSelectedRow();
        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Please select a submission from the table to inspect.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (selectedRow < filteredCandidateResults.size()) {
            ExamResult res = filteredCandidateResults.get(selectedRow);
            new AttemptReviewDialog((Frame) SwingUtilities.getWindowAncestor(this), res, examService).setVisible(true);
        }
    }

    /**
     * Resets all multi-filter controls to show the complete submission dataset.
     */
    public void resetResultFilters() {
        if (examFilterCombo != null && examFilterCombo.getItemCount() > 0) {
            examFilterCombo.setSelectedIndex(0);
        }
        if (outcomeFilterCombo != null) {
            outcomeFilterCombo.setSelectedIndex(0);
        }
        if (scoreRangeCombo != null) {
            scoreRangeCombo.setSelectedIndex(0);
        }
        if (candidateSearchField != null) {
            candidateSearchField.setText("");
        }
        applyResultFilters();
    }

    /**
     * Applies exam, outcome, score bracket, and keyword filters concurrently
     * and recomputes live analytics KPI metrics for the filtered view.
     */
    public void applyResultFilters() {
        if (resultsTableModel == null) return;
        resultsTableModel.setRowCount(0);
        filteredCandidateResults.clear();

        String selectedExam = examFilterCombo != null && examFilterCombo.getSelectedItem() != null
                ? examFilterCombo.getSelectedItem().toString() : "All Examinations";
        boolean filterAllExams = "All Examinations".equals(selectedExam);

        String outcomeSelection = outcomeFilterCombo != null && outcomeFilterCombo.getSelectedItem() != null
                ? outcomeFilterCombo.getSelectedItem().toString() : "All Outcomes";

        String scoreRange = scoreRangeCombo != null && scoreRangeCombo.getSelectedItem() != null
                ? scoreRangeCombo.getSelectedItem().toString() : "All Scores";

        String searchText = candidateSearchField != null ? candidateSearchField.getText().trim().toLowerCase() : "";

        for (ExamResult r : allCandidateResults) {
            // 1. Exam filter
            boolean examMatches = filterAllExams || (r.getExamTitle() != null && r.getExamTitle().equalsIgnoreCase(selectedExam));
            if (!examMatches) continue;

            // 2. Outcome filter
            if (outcomeSelection.contains("Passed") && !r.isPassed()) continue;
            if (outcomeSelection.contains("Failed") && r.isPassed()) continue;

            // 3. Score bracket filter
            double pct = r.getPercentage();
            if (scoreRange.contains("Distinction") && pct < 80.0) continue;
            if (scoreRange.contains("Merit") && (pct < 50.0 || pct >= 80.0)) continue;
            if (scoreRange.contains("Needs Attention") && pct >= 50.0) continue;

            // 4. Keyword search filter
            if (!searchText.isEmpty()) {
                boolean nameMatch = r.getStudentName() != null && r.getStudentName().toLowerCase().contains(searchText);
                boolean examMatch = r.getExamTitle() != null && r.getExamTitle().toLowerCase().contains(searchText);
                boolean idMatch = String.valueOf(r.getResultId()).contains(searchText);
                if (!nameMatch && !examMatch && !idMatch) continue;
            }

            filteredCandidateResults.add(r);
            resultsTableModel.addRow(new Object[]{
                    r.getResultId(),
                    r.getStudentName() != null ? r.getStudentName() : "Candidate #" + r.getUserId(),
                    r.getExamTitle() != null ? r.getExamTitle() : "Assessment #" + r.getExamId(),
                    String.format("%.1f", r.getScore()),
                    String.format("%.1f", r.getTotalMarks()),
                    String.format("%.1f%%", r.getPercentage()),
                    r.isPassed() ? "✔ PASSED" : "✘ FAILED",
                    r.getGradedAt() != null ? r.getGradedAt().toString() : "Recent"
            });
        }

        updateFilteredAnalyticsMetrics();
        if (resultsTableContainer != null) {
            resultsTableContainer.syncVisibility();
        }
    }

    private void updateFilteredAnalyticsMetrics() {
        int count = filteredCandidateResults.size();
        if (filteredCountLabel != null) {
            filteredCountLabel.setText(count + (count == 1 ? " Submission" : " Submissions"));
        }

        if (resultsCountLabel != null) {
            resultsCountLabel.setText(String.format("Showing %d of %d candidate submissions",
                    count, allCandidateResults.size()));
        }

        if (count == 0) {
            if (avgPercentageLabel != null) avgPercentageLabel.setText("0.0%");
            if (filteredPassRateLabel != null) filteredPassRateLabel.setText("0.0%");
            if (highestScoreLabel != null) highestScoreLabel.setText("0.0 / 0.0");
            return;
        }

        double pctSum = 0.0;
        int passed = 0;
        ExamResult best = filteredCandidateResults.get(0);

        for (ExamResult r : filteredCandidateResults) {
            pctSum += r.getPercentage();
            if (r.isPassed()) passed++;
            if (r.getPercentage() > best.getPercentage()
                    || (r.getPercentage() == best.getPercentage() && r.getScore() > best.getScore())) {
                best = r;
            }
        }

        double avgPct = pctSum / count;
        double passRate = ((double) passed / count) * 100.0;

        if (avgPercentageLabel != null) avgPercentageLabel.setText(String.format("%.1f%%", avgPct));
        if (filteredPassRateLabel != null) filteredPassRateLabel.setText(String.format("%.1f%%", passRate));
        if (highestScoreLabel != null) {
            highestScoreLabel.setText(String.format("%.1f / %.1f", best.getScore(), best.getTotalMarks()));
        }
    }

    /**
     * Interactive CSV export trigger writing the currently filtered candidate analytics.
     */
    private void exportResultsReport() {
        if (filteredCandidateResults.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "No candidate submissions match the current filter to export.",
                    "Nothing to Export",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("candidate_assessment_results.csv"));
        int choice = chooser.showSaveDialog(this);

        if (choice == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            boolean ok = exportFilteredResultsToCSV(file);
            if (ok) {
                JOptionPane.showMessageDialog(this,
                        String.format("%d candidate result(s) exported successfully to:\n%s",
                                filteredCandidateResults.size(), file.getAbsolutePath()),
                        "Export Successful",
                        JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, "Failed to write CSV file. Please check folder permissions.", "Export Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /**
     * Programmatic CSV export helper writing the currently filtered results dataset.
     */
    public boolean exportFilteredResultsToCSV(File targetFile) {
        if (targetFile == null || filteredCandidateResults.isEmpty()) {
            return false;
        }
        return examService.exportResultsToCSV(targetFile, filteredCandidateResults);
    }

    /**
     * Populates custom candidate results dataset into the analytics table and syncs exam filter options.
     */
    public void setCandidateResultsForDisplay(List<ExamResult> results) {
        allCandidateResults.clear();
        if (results != null) {
            allCandidateResults.addAll(results);
        }

        if (examFilterCombo != null) {
            String currentFilter = (String) examFilterCombo.getSelectedItem();
            examFilterCombo.removeAllItems();
            examFilterCombo.addItem("All Examinations");
            List<String> seenTitles = new ArrayList<>();
            for (Exam ex : examService.getAvailableExams()) {
                if (ex.getTitle() != null && !seenTitles.contains(ex.getTitle())) {
                    seenTitles.add(ex.getTitle());
                    examFilterCombo.addItem(ex.getTitle());
                }
            }
            for (ExamResult r : allCandidateResults) {
                if (r.getExamTitle() != null && !seenTitles.contains(r.getExamTitle())) {
                    seenTitles.add(r.getExamTitle());
                    examFilterCombo.addItem(r.getExamTitle());
                }
            }
            if (currentFilter != null) {
                examFilterCombo.setSelectedItem(currentFilter);
            }
        }

        applyResultFilters();
    }

    private JPanel createMetricCard(String title, JLabel valueLabel, Color accentColor) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(UIStyleHelper.createRoundedCardBorder(16, 20));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(AppConstants.FONT_SMALL);
        titleLbl.setForeground(AppConstants.COLOR_TEXT_MUTED);

        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 26));
        valueLabel.setForeground(accentColor);

        card.add(titleLbl, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    public void refreshData() {
        User user = SessionManager.getCurrentUser();
        if (user != null) {
            adminNameLabel.setText("Admin: " + user.getFullName());
        }

        // Refresh exams
        allConfiguredExams.clear();
        List<Exam> exams = examService.getAvailableExams();
        allConfiguredExams.addAll(exams);
        totalExamsLabel.setText(String.valueOf(exams.size()));
        filterAdminExams();

        // Refresh question bank
        allBankQuestions.clear();
        List<Question> bankQuestions = examService.getAllQuestionBank();
        allBankQuestions.addAll(bankQuestions);
        totalQuestionsLabel.setText(String.valueOf(bankQuestions.size()));

        if (questionSubjectFilterCombo != null) {
            String prevSubject = (String) questionSubjectFilterCombo.getSelectedItem();
            questionSubjectFilterCombo.removeAllItems();
            questionSubjectFilterCombo.addItem("All Subjects");
            List<String> seenSubjects = new ArrayList<>();
            for (Question q : bankQuestions) {
                if (q.getSubject() != null && !q.getSubject().trim().isEmpty() && !seenSubjects.contains(q.getSubject())) {
                    seenSubjects.add(q.getSubject());
                    questionSubjectFilterCombo.addItem(q.getSubject());
                }
            }
            if (prevSubject != null && seenSubjects.contains(prevSubject)) {
                questionSubjectFilterCombo.setSelectedItem(prevSubject);
            }
        }
        filterQuestionBank();

        // Refresh Results & Reports
        List<ExamResult> results = examService.getAllCandidateResults();
        setCandidateResultsForDisplay(results);

        // Calculate dynamic system completion / pass rate
        if (!results.isEmpty()) {
            int passedCount = 0;
            for (ExamResult r : results) {
                if (r.isPassed()) passedCount++;
            }
            double passRate = ((double) passedCount / results.size()) * 100.0;
            completionRateLabel.setText(String.format("%.0f%%", passRate));
        } else {
            completionRateLabel.setText("N/A");
        }
    }

    public JTable getResultsTable() {
        return resultsTable;
    }

    public DefaultTableModel getResultsTableModel() {
        return resultsTableModel;
    }

    public JComboBox<String> getExamFilterCombo() {
        return examFilterCombo;
    }

    public JComboBox<String> getOutcomeFilterCombo() {
        return outcomeFilterCombo;
    }

    public JComboBox<String> getScoreRangeCombo() {
        return scoreRangeCombo;
    }

    public JTextField getCandidateSearchField() {
        return candidateSearchField;
    }

    public JButton getExportBtn() {
        return exportBtn;
    }

    public JButton getResetFiltersBtn() {
        return resetFiltersBtn;
    }

    public JLabel getResultsCountLabel() {
        return resultsCountLabel;
    }

    public JLabel getFilteredCountLabel() {
        return filteredCountLabel;
    }

    public JLabel getAvgPercentageLabel() {
        return avgPercentageLabel;
    }

    public JLabel getFilteredPassRateLabel() {
        return filteredPassRateLabel;
    }

    public JLabel getHighestScoreLabel() {
        return highestScoreLabel;
    }

    public List<ExamResult> getFilteredCandidateResults() {
        return Collections.unmodifiableList(filteredCandidateResults);
    }

    public List<ExamResult> getAllCandidateResults() {
        return Collections.unmodifiableList(allCandidateResults);
    }

    public UIStyleHelper.TableEmptyStateContainer getResultsTableContainer() {
        return resultsTableContainer;
    }

    public UIStyleHelper.TableEmptyStateContainer getExamsTableContainer() {
        return examsTableContainer;
    }

    /**
     * Filters Examination Papers table by title keyword and Active/Inactive status.
     */
    public void filterAdminExams() {
        if (examsTableModel == null) return;
        examsTableModel.setRowCount(0);

        String query = examTitleSearchField != null ? examTitleSearchField.getText().trim().toLowerCase() : "";
        String statusFilter = examStatusFilterCombo != null && examStatusFilterCombo.getSelectedItem() != null
                ? examStatusFilterCombo.getSelectedItem().toString() : "All Statuses";

        for (Exam ex : allConfiguredExams) {
            boolean matchesStatus = "All Statuses".equals(statusFilter)
                    || ("Active".equals(statusFilter) && ex.isActive())
                    || ("Inactive".equals(statusFilter) && !ex.isActive());
            if (!matchesStatus) continue;

            boolean matchesQuery = query.isEmpty()
                    || (ex.getTitle() != null && ex.getTitle().toLowerCase().contains(query))
                    || String.valueOf(ex.getExamId()).contains(query);
            if (!matchesQuery) continue;

            examsTableModel.addRow(new Object[]{
                    ex.getExamId(),
                    ex.getTitle(),
                    ex.getDurationMinutes(),
                    ex.getTotalQuestions(),
                    ex.getTotalMarks(),
                    ex.getPassingPercentage() + "%",
                    ex.isActive() ? "Active" : "Inactive"
            });
        }

        if (examsTableContainer != null) {
            examsTableContainer.syncVisibility();
        }
    }

    /**
     * Filters the Central Reusable Question Bank by subject category and question statement keyword.
     */
    public void filterQuestionBank() {
        if (questionsTableModel == null) return;
        questionsTableModel.setRowCount(0);

        String selectedSubject = questionSubjectFilterCombo != null && questionSubjectFilterCombo.getSelectedItem() != null
                ? questionSubjectFilterCombo.getSelectedItem().toString() : "All Subjects";
        boolean allSubjects = "All Subjects".equals(selectedSubject);
        String query = questionSearchField != null ? questionSearchField.getText().trim().toLowerCase() : "";

        for (Question q : allBankQuestions) {
            boolean matchesSubject = allSubjects || (q.getSubject() != null && q.getSubject().equalsIgnoreCase(selectedSubject));
            if (!matchesSubject) continue;

            boolean matchesQuery = query.isEmpty()
                    || (q.getQuestionText() != null && q.getQuestionText().toLowerCase().contains(query))
                    || (q.getSubject() != null && q.getSubject().toLowerCase().contains(query))
                    || String.valueOf(q.getQuestionId()).contains(query);
            if (!matchesQuery) continue;

            questionsTableModel.addRow(new Object[]{
                    q.getQuestionId(),
                    q.getSubject(),
                    q.getQuestionText(),
                    "Option " + q.getCorrectOption(),
                    q.getMarks()
            });
        }

        if (questionCountLabel != null) {
            questionCountLabel.setText(String.format("Showing %d of %d questions",
                    questionsTableModel.getRowCount(), allBankQuestions.size()));
        }
        if (questionsTableContainer != null) {
            questionsTableContainer.syncVisibility();
        }
    }

    public DefaultTableModel getExamsTableModel() {
        return examsTableModel;
    }

    public DefaultTableModel getQuestionsTableModel() {
        return questionsTableModel;
    }

    public JTextField getExamTitleSearchField() {
        return examTitleSearchField;
    }

    public JComboBox<String> getExamStatusFilterCombo() {
        return examStatusFilterCombo;
    }

    public JComboBox<String> getQuestionSubjectFilterCombo() {
        return questionSubjectFilterCombo;
    }

    public JTextField getQuestionSearchField() {
        return questionSearchField;
    }

    public JLabel getQuestionCountLabel() {
        return questionCountLabel;
    }

    public UIStyleHelper.TableEmptyStateContainer getQuestionsTableContainer() {
        return questionsTableContainer;
    }
}
