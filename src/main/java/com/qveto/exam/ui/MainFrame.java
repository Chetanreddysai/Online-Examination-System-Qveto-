package com.qveto.exam.ui;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Question;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.util.AppConstants;
import com.qveto.exam.util.DBConnection;
import com.qveto.exam.util.SessionManager;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * Main application window utilizing CardLayout for seamless screen transitions.
 * Coordinates views between Login, Registration, Admin Dashboard, Student Dashboard,
 * Timed Examination, and Results Breakdown.
 */
public class MainFrame extends JFrame {

    private final CardLayout cardLayout;
    private final JPanel cardsPanel;

    private final AuthService authService;
    private final ExamService examService;

    private LoginPanel loginPanel;
    private RegisterPanel registerPanel;
    private AdminDashboardPanel adminDashboardPanel;
    private StudentDashboardPanel studentDashboardPanel;
    private TimedExamPanel timedExamPanel;
    private ExamResultPanel examResultPanel;

    public MainFrame() {
        super(AppConstants.APP_TITLE + " - " + AppConstants.APP_VERSION);
        this.authService = new AuthService();
        this.examService = new ExamService();

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                handleWindowClose();
            }
        });
        setSize(1024, 680);
        setMinimumSize(new Dimension(860, 580));
        setLocationRelativeTo(null);

        // Initialize CardLayout container
        cardLayout = new CardLayout();
        cardsPanel = new JPanel(cardLayout);
        cardsPanel.setBackground(AppConstants.COLOR_BACKGROUND);

        initViews();

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(cardsPanel, BorderLayout.CENTER);

        // Show login by default
        showCard(AppConstants.CARD_LOGIN);
    }

    private void initViews() {
        loginPanel = new LoginPanel(this, authService);
        registerPanel = new RegisterPanel(this, authService);
        adminDashboardPanel = new AdminDashboardPanel(this, authService, examService);
        studentDashboardPanel = new StudentDashboardPanel(this, authService, examService);
        timedExamPanel = new TimedExamPanel(this, examService);
        examResultPanel = new ExamResultPanel(this);

        cardsPanel.add(loginPanel, AppConstants.CARD_LOGIN);
        cardsPanel.add(registerPanel, AppConstants.CARD_REGISTER);
        cardsPanel.add(adminDashboardPanel, AppConstants.CARD_ADMIN_DASHBOARD);
        cardsPanel.add(studentDashboardPanel, AppConstants.CARD_STUDENT_DASHBOARD);
        cardsPanel.add(timedExamPanel, AppConstants.CARD_TIMED_EXAM);
        cardsPanel.add(examResultPanel, AppConstants.CARD_RESULT);
    }

    /**
     * Launches a timed examination session for a candidate.
     */
    public void startExam(Exam exam) {
        timedExamPanel.startAssessment(exam);
        showCard(AppConstants.CARD_TIMED_EXAM);
    }

    /**
     * Transitions from an active test session to the final scored results view.
     */
    public void showExamResult(ExamResult result, Exam exam, List<Question> questions, Map<Integer, String> selectedAnswers) {
        examResultPanel.displayResult(result, exam, questions, selectedAnswers);
        showCard(AppConstants.CARD_RESULT);
    }

    /**
     * Navigates to a specific card panel by name.
     */
    public void showCard(String cardName) {
        if (cardName == null || cardName.trim().isEmpty()) {
            return;
        }
        if (AppConstants.CARD_ADMIN_DASHBOARD.equals(cardName)) {
            adminDashboardPanel.refreshData();
        } else if (AppConstants.CARD_STUDENT_DASHBOARD.equals(cardName)) {
            studentDashboardPanel.refreshData();
        } else if (AppConstants.CARD_LOGIN.equals(cardName)) {
            loginPanel.resetFields();
        }
        cardLayout.show(cardsPanel, cardName);
    }

    public void handleLogout() {
        if (timedExamPanel != null && timedExamPanel.isExamActive()) {
            int examChoice = JOptionPane.showConfirmDialog(
                    this,
                    "⚠️ WARNING: You are currently attending an active examination!\n" +
                    "Logging out now will permanently ABANDON your attempt and lock your answers.\n\n" +
                    "Are you sure you want to abandon the exam and log out?",
                    "Active Exam In Progress",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );
            if (examChoice == JOptionPane.YES_OPTION) {
                timedExamPanel.abandonActiveSession();
                authService.logout();
                showCard(AppConstants.CARD_LOGIN);
            }
            return;
        }

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Are you sure you want to log out?",
                "Confirm Logout",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (choice == JOptionPane.YES_OPTION) {
            authService.logout();
            showCard(AppConstants.CARD_LOGIN);
        }
    }

    public void handleWindowClose() {
        if (timedExamPanel != null && timedExamPanel.isExamActive()) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "⚠️ WARNING: An active assessment is currently in progress!\n\n" +
                    "Closing the window will immediately ABANDON your attempt and lock your answers.\n" +
                    "Unfinished attempts cannot be resumed after abandonment.\n\n" +
                    "Are you sure you want to exit and abandon this exam?",
                    "Active Exam In Progress",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );
            if (choice == JOptionPane.YES_OPTION) {
                timedExamPanel.abandonActiveSession();
                dispose();
                System.exit(0);
            }
        } else {
            dispose();
            System.exit(0);
        }
    }

    public TimedExamPanel getTimedExamPanel() {
        return timedExamPanel;
    }
}
