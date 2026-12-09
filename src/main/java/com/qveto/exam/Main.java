package com.qveto.exam;

import com.qveto.exam.ui.MainFrame;
import com.qveto.exam.web.WebServer;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.BindException;
import java.net.URI;

/**
 * Main application entrypoint for the Qveto Online Examination System (Project 3).
 * Starts the embedded Java HTTP Web Server and launches the web application in the
 * system browser (or launches the legacy Swing desktop shell with --desktop).
 */
public class Main {

    public static void main(String[] args) {
        boolean desktopMode = args != null && java.util.Arrays.asList(args).contains("--desktop");
        if (desktopMode) {
            launchDesktopSwing();
            return;
        }
        launchWebServer();
    }

    private static void launchWebServer() {
        int desiredPort = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            try {
                desiredPort = Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {}
        }

        try {
            WebServer webServer;
            try {
                webServer = new WebServer(desiredPort);
            } catch (BindException busy) {
                webServer = new WebServer(0);
            }

            webServer.start();
            String url = webServer.getBaseUrl();

            System.out.println("========================================================");
            System.out.println("  Qveto Online Examination System — Website Running");
            System.out.println("  URL: " + url);
            System.out.println("  Press Ctrl+C in this window to stop the web server.");
            System.out.println("========================================================");

            if (!GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported()) {
                try {
                    Desktop.getDesktop().browse(new URI(url));
                } catch (Exception ignored) {}
            }
        } catch (IOException e) {
            e.printStackTrace();
            System.err.println("[Main] Failed to start web server: " + e.getMessage());
        }
    }

    private static void launchDesktopSwing() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            System.err.println("[Main] Could not set system look-and-feel: " + e.getMessage());
        }

        SwingUtilities.invokeLater(() -> {
            try {
                MainFrame frame = new MainFrame();
                frame.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(
                        null,
                        "Failed to initialize Online Examination System: " + e.getMessage(),
                        "Startup Error",
                        JOptionPane.ERROR_MESSAGE
                );
            }
        });
    }
}
