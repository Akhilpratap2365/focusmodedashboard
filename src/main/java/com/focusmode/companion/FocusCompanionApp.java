package com.focusmode.companion;

import com.focusmode.entity.ProtectedApps;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Visible Windows 10/11 Desktop Companion Agent for FocusMode Dashboard.
 *
 * Launch directly from IntelliJ IDEA (FocusCompanionApp.main) or via run-companion.bat.
 * Features:
 * - Always-visible status window (never stealth/hidden)
 * - Explicit 6-digit pairing with the browser dashboard
 * - Live countdown synced with backend + local auto-expiry
 * - Prominent local Stop button that immediately restores normal operation even offline
 * - Automatic connection-loss recovery and offline stop reconciliation
 */
public class FocusCompanionApp extends JFrame {

    private static final String AGENT_VERSION = "1.0.0";
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final CompanionStateStore stateStore = new CompanionStateStore();
    private final WindowsAppController appController = new WindowsAppController();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

    // UI Components
    private final JLabel statusBadge = new JLabel("Not Paired");
    private final JLabel connectionBanner = new JLabel(" ");
    private final JTextField serverUrlField = new JTextField(22);
    private final JTextField deviceNameField = new JTextField(16);
    private final JTextField pairingCodeField = new JTextField(8);
    private final JButton pairButton = new JButton("Pair With Dashboard");
    private final JButton unpairButton = new JButton("Unpair");

    private final JLabel sessionPolicyLabel = new JLabel("No active focus session");
    private final JLabel countdownLabel = new JLabel("00:00");
    private final JLabel reminderBanner = new JLabel("Ready. Browsers, this agent, and Windows OS tools always remain accessible.");
    private final JTextArea coveredAppsArea = new JTextArea(3, 28);
    private final JTextArea protectedAppsArea = new JTextArea(3, 28);
    private final JButton localStopButton = new JButton("Stop Focus Session Locally & Restore Normal Operation");
    private final JTextArea activityLog = new JTextArea(8, 52);

    // Runtime state
    private volatile Long activeSessionId = null;
    private volatile Instant activeExpiresAt = null;
    private volatile String activePolicyName = null;
    private volatile List<String> activeCoveredApps = List.of();
    private volatile List<String> activeAppliedActions = List.of();
    private volatile int reminderIntervalSeconds = 600;
    private volatile Instant lastReminderAt = Instant.EPOCH;
    private volatile boolean connectionLost = false;

    public FocusCompanionApp() {
        super("FocusMode Desktop Companion (" + (new WindowsAppController().isWindowsOs() ? "Windows Agent" : "Simulation Mode") + ")");
        buildUi();
        restoreLocalStateOnStartup();
        startBackgroundLoops();
    }

    private void buildUi() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(720, 680);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));
        root.setBackground(new Color(15, 23, 42));
        setContentPane(root);

        // Header
        JPanel header = new JPanel(new BorderLayout(8, 4));
        header.setOpaque(false);
        JLabel title = new JLabel("FocusMode Desktop Companion");
        title.setFont(new Font("SansSerif", Font.BOLD, 20));
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("Visible Voluntary Agent · "
                + (appController.isWindowsOs() ? "Windows 10/11 Win32 Mode" : "Cross-Platform Safe Simulation Mode"));
        subtitle.setForeground(new Color(148, 163, 184));

        JPanel titleBox = new JPanel(new GridLayout(2, 1));
        titleBox.setOpaque(false);
        titleBox.add(title);
        titleBox.add(subtitle);

        statusBadge.setOpaque(true);
        statusBadge.setBackground(new Color(71, 85, 105));
        statusBadge.setForeground(Color.WHITE);
        statusBadge.setFont(new Font("SansSerif", Font.BOLD, 12));
        statusBadge.setBorder(new EmptyBorder(6, 12, 6, 12));

        header.add(titleBox, BorderLayout.WEST);
        header.add(statusBadge, BorderLayout.EAST);

        connectionBanner.setForeground(new Color(251, 191, 36));
        connectionBanner.setFont(new Font("SansSerif", Font.BOLD, 12));
        header.add(connectionBanner, BorderLayout.SOUTH);

        root.add(header, BorderLayout.NORTH);

        // Center container
        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));

        // 1. Pairing Card
        JPanel pairCard = createCard("1. Explicit Device Pairing");
        pairCard.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        serverUrlField.setText(stateStore.getServerUrl());
        deviceNameField.setText(stateStore.getDeviceName().isBlank() ? defaultHostName() : stateStore.getDeviceName());
        pairingCodeField.setToolTipText("Enter the 6-digit code generated in the browser dashboard");

        gbc.gridx = 0; gbc.gridy = 0; pairCard.add(styledLabel("Server URL:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; pairCard.add(serverUrlField, gbc);
        gbc.gridx = 2; gbc.weightx = 0; pairCard.add(styledLabel("Device Name:"), gbc);
        gbc.gridx = 3; gbc.weightx = 0.8; pairCard.add(deviceNameField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0; pairCard.add(styledLabel("6-Digit Code:"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.5; pairCard.add(pairingCodeField, gbc);

        JPanel pairBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pairBtns.setOpaque(false);
        styleButton(pairButton, new Color(37, 99, 235));
        styleButton(unpairButton, new Color(71, 85, 105));
        pairBtns.add(pairButton);
        pairBtns.add(unpairButton);

        gbc.gridx = 2; gbc.gridy = 1; gbc.gridwidth = 2; pairCard.add(pairBtns, gbc);

        pairButton.addActionListener(e -> performExplicitPairing());
        unpairButton.addActionListener(e -> performUnpair());

        center.add(pairCard);
        center.add(Box.createVerticalStrut(10));

        // 2. Active Session Card
        JPanel sessionCard = createCard("2. Active Focus Session & Local Stop Control");
        sessionCard.setLayout(new BorderLayout(10, 10));

        JPanel timerHeader = new JPanel(new BorderLayout());
        timerHeader.setOpaque(false);
        sessionPolicyLabel.setForeground(new Color(226, 232, 240));
        sessionPolicyLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        countdownLabel.setForeground(new Color(56, 189, 248));
        countdownLabel.setFont(new Font("Monospaced", Font.BOLD, 42));
        countdownLabel.setHorizontalAlignment(SwingConstants.CENTER);

        reminderBanner.setForeground(new Color(134, 239, 172));
        reminderBanner.setFont(new Font("SansSerif", Font.PLAIN, 12));
        reminderBanner.setHorizontalAlignment(SwingConstants.CENTER);

        timerHeader.add(sessionPolicyLabel, BorderLayout.NORTH);
        timerHeader.add(countdownLabel, BorderLayout.CENTER);
        timerHeader.add(reminderBanner, BorderLayout.SOUTH);
        sessionCard.add(timerHeader, BorderLayout.NORTH);

        // Covered vs Protected apps transparency view
        JPanel appsGrid = new JPanel(new GridLayout(1, 2, 10, 0));
        appsGrid.setOpaque(false);

        configureReadOnlyArea(coveredAppsArea, "No covered apps active");
        configureReadOnlyArea(protectedAppsArea, String.join("\n", ProtectedApps.ALWAYS_ACCESSIBLE));

        JPanel coveredBox = new JPanel(new BorderLayout(4, 4));
        coveredBox.setOpaque(false);
        coveredBox.add(styledLabel("Covered Distraction Apps (Minimized Only):"), BorderLayout.NORTH);
        coveredBox.add(new JScrollPane(coveredAppsArea), BorderLayout.CENTER);

        JPanel protectedBox = new JPanel(new BorderLayout(4, 4));
        protectedBox.setOpaque(false);
        protectedBox.add(styledLabel("Always Accessible (Never Touched):"), BorderLayout.NORTH);
        protectedBox.add(new JScrollPane(protectedAppsArea), BorderLayout.CENTER);

        appsGrid.add(coveredBox);
        appsGrid.add(protectedBox);
        sessionCard.add(appsGrid, BorderLayout.CENTER);

        styleButton(localStopButton, new Color(220, 38, 38));
        localStopButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        localStopButton.setPreferredSize(new Dimension(200, 44));
        localStopButton.setEnabled(false);
        localStopButton.addActionListener(e -> stopSessionLocally("Stopped locally via desktop companion button"));
        sessionCard.add(localStopButton, BorderLayout.SOUTH);

        center.add(sessionCard);
        center.add(Box.createVerticalStrut(10));

        // 3. Activity Log
        JPanel logCard = createCard("3. Companion Audit & Recovery Log");
        logCard.setLayout(new BorderLayout());
        activityLog.setEditable(false);
        activityLog.setFont(new Font("Monospaced", Font.PLAIN, 11));
        activityLog.setBackground(new Color(2, 6, 23));
        activityLog.setForeground(new Color(203, 213, 225));
        logCard.add(new JScrollPane(activityLog), BorderLayout.CENTER);
        center.add(logCard);

        root.add(center, BorderLayout.CENTER);

        // Ensure normal operation is restored if window is closed
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (appController.hasHiddenWindows()) {
                appController.restoreAllNormalOperation(msg -> {});
            }
        }));
    }

    private void restoreLocalStateOnStartup() {
        String token = stateStore.getDeviceToken();
        if (!token.isBlank()) {
            updateStatusBadge("Paired (Connecting...)", new Color(202, 138, 4));
            log("Loaded saved pairing for " + stateStore.getDeviceName() + " (" + stateStore.getUserEmail() + ")");
        } else {
            log("Companion started. Generate a 6-digit pairing code in the browser dashboard to pair.");
        }

        Long savedSessionId = stateStore.getActiveSessionId();
        long savedExpires = stateStore.getActiveExpiresAt();
        if (savedSessionId != null && savedExpires > 0) {
            Instant exp = Instant.ofEpochSecond(savedExpires);
            if (exp.isBefore(Instant.now())) {
                log("Recovered expired session #" + savedSessionId + " from previous run. Restoring normal operation.");
                appController.restoreAllNormalOperation(this::log);
                stateStore.clearActiveSession();
                stateStore.savePendingRecovery(savedSessionId, "EXPIRED_OFFLINE",
                        "Session expired while companion was offline; normal operation restored");
            } else {
                activeSessionId = savedSessionId;
                activeExpiresAt = exp;
                activePolicyName = stateStore.getActivePolicyName();
                activeCoveredApps = splitCsv(stateStore.getActiveCoveredApps());
                activeAppliedActions = splitCsv(stateStore.getActiveAppliedActions());
                refreshSessionUi();
                log("Restored in-progress session #" + savedSessionId + " from local state.");
            }
        }
    }

    private void startBackgroundLoops() {
        // 1-second local countdown + auto-expiry + reminder loop (works even offline!)
        scheduler.scheduleAtFixedRate(this::onLocalTick, 1, 1, TimeUnit.SECONDS);

        // 4-second server heartbeat + reconnection recovery loop
        scheduler.scheduleAtFixedRate(this::sendHeartbeatAndSync, 2, 4, TimeUnit.SECONDS);
    }

    private void onLocalTick() {
        if (activeSessionId == null || activeExpiresAt == null) {
            return;
        }
        long remaining = Duration.between(Instant.now(), activeExpiresAt).getSeconds();
        if (remaining <= 0) {
            Long expiredId = activeSessionId;
            log("Timed session #" + expiredId + " reached expiry. Restoring normal operation.");
            appController.restoreAllNormalOperation(this::log);
            clearLocalActiveSession();
            if (connectionLost) {
                stateStore.savePendingRecovery(expiredId, "EXPIRED_OFFLINE",
                        "Timed session expired locally while offline; normal operation restored");
            }
            SwingUtilities.invokeLater(() -> {
                reminderBanner.setText("Focus session completed! Normal desktop operation has been restored.");
                refreshSessionUi();
            });
            return;
        }

        // Gentle voluntary reminder inside the visible companion window
        if (activeAppliedActions.contains("SHOW_REMINDER_BANNER")
                && Duration.between(lastReminderAt, Instant.now()).getSeconds() >= reminderIntervalSeconds) {
            lastReminderAt = Instant.now();
            SwingUtilities.invokeLater(() ->
                    reminderBanner.setText("Focus Reminder: Stay on task — you can stop locally anytime."));
        }

        long mins = remaining / 60;
        long secs = remaining % 60;
        SwingUtilities.invokeLater(() ->
                countdownLabel.setText(String.format("%02d:%02d", mins, secs)));
    }

    private void performExplicitPairing() {
        String serverUrl = normalizeUrl(serverUrlField.getText());
        String code = pairingCodeField.getText().trim();
        String deviceName = deviceNameField.getText().trim();
        if (code.length() != 6) {
            JOptionPane.showMessageDialog(this, "Please enter the 6-digit pairing code shown in the browser dashboard.");
            return;
        }
        if (deviceName.isEmpty()) {
            deviceName = defaultHostName();
        }
        final String finalName = deviceName;
        String osName = System.getProperty("os.name", "Windows 11");

        pairButton.setEnabled(false);
        log("Submitting explicit pairing code " + code + " to " + serverUrl + "...");

        scheduler.execute(() -> {
            try {
                String json = "{"
                        + "\"pairingCode\":\"" + escapeJson(code) + "\","
                        + "\"deviceName\":\"" + escapeJson(finalName) + "\","
                        + "\"osName\":\"" + escapeJson(osName) + "\","
                        + "\"agentVersion\":\"" + AGENT_VERSION + "\""
                        + "}";

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(serverUrl + "/api/devices/pair/confirm"))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(5))
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    String body = response.body();
                    String token = extractJsonString(body, "deviceToken");
                    String email = extractJsonString(body, "userEmail");
                    stateStore.savePairing(serverUrl, token, finalName, email);
                    connectionLost = false;
                    SwingUtilities.invokeLater(() -> {
                        pairingCodeField.setText("");
                        updateStatusBadge("Paired & Online", new Color(22, 163, 74));
                        connectionBanner.setText(" ");
                        pairButton.setEnabled(true);
                    });
                    log("Explicit pairing confirmed for account " + email + "!");
                } else {
                    String err = extractJsonString(response.body(), "error");
                    log("Pairing rejected (" + response.statusCode() + "): " + (err.isEmpty() ? response.body() : err));
                    SwingUtilities.invokeLater(() -> {
                        pairButton.setEnabled(true);
                        JOptionPane.showMessageDialog(this, "Pairing failed: " + (err.isEmpty() ? response.body() : err));
                    });
                }
            } catch (Exception ex) {
                log("Pairing connection error: " + ex.getMessage());
                SwingUtilities.invokeLater(() -> {
                    pairButton.setEnabled(true);
                    JOptionPane.showMessageDialog(this, "Could not reach server at " + serverUrl + ": " + ex.getMessage());
                });
            }
        });
    }

    private void performUnpair() {
        if (activeSessionId != null) {
            stopSessionLocally("Unpaired companion locally");
        }
        stateStore.clearPairing();
        updateStatusBadge("Not Paired", new Color(71, 85, 105));
        connectionBanner.setText(" ");
        log("Companion unpaired locally.");
    }

    private void sendHeartbeatAndSync() {
        String token = stateStore.getDeviceToken();
        if (token == null || token.isBlank()) {
            return;
        }
        String serverUrl = normalizeUrl(stateStore.getServerUrl());

        try {
            // 1. Flush any pending offline recovery first
            Long pendingId = stateStore.getPendingRecoverySessionId();
            if (pendingId != null) {
                String recJson = "{"
                        + "\"sessionId\":" + pendingId + ","
                        + "\"offlineAction\":\"" + escapeJson(stateStore.getPendingRecoveryAction()) + "\","
                        + "\"reason\":\"" + escapeJson(stateStore.getPendingRecoveryReason()) + "\","
                        + "\"restoredNormally\":true"
                        + "}";
                HttpRequest recReq = HttpRequest.newBuilder()
                        .uri(URI.create(serverUrl + "/api/companion/sync-recovery"))
                        .header("Content-Type", "application/json")
                        .header("X-Device-Token", token)
                        .timeout(Duration.ofSeconds(4))
                        .POST(HttpRequest.BodyPublishers.ofString(recJson))
                        .build();
                HttpResponse<String> recResp = httpClient.send(recReq, HttpResponse.BodyHandlers.ofString());
                if (recResp.statusCode() >= 200 && recResp.statusCode() < 300) {
                    log("Synced offline recovery for session #" + pendingId + " to server.");
                    stateStore.clearPendingRecovery();
                }
            }

            // 2. Send periodic heartbeat
            String hbJson = "{"
                    + "\"agentVersion\":\"" + AGENT_VERSION + "\","
                    + "\"activeSessionId\":" + (activeSessionId != null ? activeSessionId : "null") + ","
                    + "\"windowsCurrentlyHidden\":" + appController.hasHiddenWindows()
                    + "}";

            HttpRequest hbReq = HttpRequest.newBuilder()
                    .uri(URI.create(serverUrl + "/api/companion/heartbeat"))
                    .header("Content-Type", "application/json")
                    .header("X-Device-Token", token)
                    .timeout(Duration.ofSeconds(4))
                    .POST(HttpRequest.BodyPublishers.ofString(hbJson))
                    .build();

            HttpResponse<String> response = httpClient.send(hbReq, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401) {
                log("Device token was revoked from the dashboard. Restoring normal operation and unpairing.");
                appController.restoreAllNormalOperation(this::log);
                clearLocalActiveSession();
                stateStore.clearPairing();
                SwingUtilities.invokeLater(() -> {
                    updateStatusBadge("Revoked — Re-pair Needed", new Color(185, 28, 28));
                    refreshSessionUi();
                });
                return;
            }
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                if (connectionLost) {
                    connectionLost = false;
                    log("Connection to dashboard restored! Synced state with server.");
                    SwingUtilities.invokeLater(() -> connectionBanner.setText(" "));
                }
                SwingUtilities.invokeLater(() -> updateStatusBadge("Paired & Online", new Color(22, 163, 74)));
                handleHeartbeatPayload(response.body());
            }
        } catch (Exception ex) {
            if (!connectionLost) {
                connectionLost = true;
                log("Connection lost to dashboard (" + ex.getMessage() + "). Local countdown & stop remain active.");
                SwingUtilities.invokeLater(() -> {
                    updateStatusBadge("Offline — Local Recovery Active", new Color(217, 119, 6));
                    connectionBanner.setText("Connection lost: local timer & Stop button still work; will auto-sync on reconnect.");
                });
            }
        }
    }

    private void handleHeartbeatPayload(String body) {
        boolean shouldRestore = body.contains("\"shouldRestoreNormalOperation\":true");
        boolean hasActiveSession = body.contains("\"activeSession\":{");

        if (!hasActiveSession) {
            if (activeSessionId != null || shouldRestore || appController.hasHiddenWindows()) {
                log("Dashboard reports no active session. Restoring normal desktop operation.");
                appController.restoreAllNormalOperation(this::log);
                clearLocalActiveSession();
                SwingUtilities.invokeLater(() -> {
                    reminderBanner.setText("Normal operation restored. Ready for your next focus session.");
                    refreshSessionUi();
                });
            }
            return;
        }

        // Extract active session details from activeSession sub-object
        int idx = body.indexOf("\"activeSession\":{");
        String sessionJson = body.substring(idx);
        Long serverSessionId = extractJsonLong(sessionJson, "id");
        String policyName = extractJsonString(sessionJson, "policyName");
        String expiresAtStr = extractJsonString(sessionJson, "expiresAt");
        List<String> covered = extractJsonStringArray(sessionJson, "coveredApps");
        List<String> actions = extractJsonStringArray(sessionJson, "appliedActions");
        Long remMin = extractJsonLong(sessionJson, "reminderIntervalMinutes");

        if (serverSessionId == null || expiresAtStr.isBlank()) {
            return;
        }

        boolean isNewSession = !serverSessionId.equals(activeSessionId);
        activeSessionId = serverSessionId;
        activePolicyName = policyName;
        activeExpiresAt = Instant.parse(expiresAtStr);
        activeCoveredApps = covered;
        activeAppliedActions = actions;
        reminderIntervalSeconds = remMin != null ? (int) Math.max(30, remMin * 60) : 600;

        stateStore.saveActiveSession(
                activeSessionId,
                activeExpiresAt.getEpochSecond(),
                activePolicyName,
                String.join(",", activeCoveredApps),
                String.join(",", activeAppliedActions)
        );

        if (isNewSession) {
            lastReminderAt = Instant.now();
            log("Started voluntary focus session #" + activeSessionId + " (" + activePolicyName + ").");
            if (activeAppliedActions.contains("MINIMIZE_DISTRACTIONS")) {
                appController.minimizeCoveredApps(activeCoveredApps, this::log);
            }
            SwingUtilities.invokeLater(() -> {
                reminderBanner.setText("Focus Mode active (" + activePolicyName + "). Press Stop below anytime.");
                refreshSessionUi();
            });
        } else if (activeAppliedActions.contains("MINIMIZE_DISTRACTIONS")) {
            // Gently keep newly opened covered distraction apps minimized during the session
            appController.minimizeCoveredApps(activeCoveredApps, msg -> {});
        }
    }

    private void stopSessionLocally(String reason) {
        Long sessionToStop = activeSessionId;
        if (sessionToStop == null) {
            appController.restoreAllNormalOperation(this::log);
            return;
        }

        // 1. Immediately restore normal operation locally (never wait on network!)
        log("Local Stop pressed for session #" + sessionToStop + ". Restoring normal operation immediately...");
        appController.restoreAllNormalOperation(this::log);
        clearLocalActiveSession();
        SwingUtilities.invokeLater(() -> {
            reminderBanner.setText("Stopped locally! Normal desktop operation has been restored.");
            refreshSessionUi();
        });

        // 2. Notify backend via POST /api/focus-sessions/{id}/stop (or queue for offline recovery)
        String token = stateStore.getDeviceToken();
        String serverUrl = normalizeUrl(stateStore.getServerUrl());
        if (token == null || token.isBlank()) {
            return;
        }

        scheduler.execute(() -> {
            try {
                String stopJson = "{"
                        + "\"stoppedBy\":\"LOCAL_COMPANION\","
                        + "\"reason\":\"" + escapeJson(reason) + "\","
                        + "\"restoredNormally\":true"
                        + "}";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(serverUrl + "/api/focus-sessions/" + sessionToStop + "/stop"))
                        .header("Content-Type", "application/json")
                        .header("X-Device-Token", token)
                        .timeout(Duration.ofSeconds(4))
                        .POST(HttpRequest.BodyPublishers.ofString(stopJson))
                        .build();

                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    log("Confirmed local stop of session #" + sessionToStop + " with dashboard.");
                } else {
                    log("Server returned " + resp.statusCode() + " on local stop; queued for recovery sync.");
                    stateStore.savePendingRecovery(sessionToStop, "STOPPED_LOCALLY", reason);
                }
            } catch (Exception ex) {
                log("Server unreachable during local stop. Queued offline recovery for session #" + sessionToStop + ".");
                stateStore.savePendingRecovery(sessionToStop, "STOPPED_LOCALLY", reason);
            }
        });
    }

    private void clearLocalActiveSession() {
        activeSessionId = null;
        activeExpiresAt = null;
        activePolicyName = null;
        activeCoveredApps = List.of();
        activeAppliedActions = List.of();
        stateStore.clearActiveSession();
    }

    private void refreshSessionUi() {
        if (activeSessionId == null) {
            sessionPolicyLabel.setText("No active focus session");
            countdownLabel.setText("00:00");
            coveredAppsArea.setText("No covered distraction apps active.");
            localStopButton.setEnabled(false);
        } else {
            sessionPolicyLabel.setText("Active Session #" + activeSessionId + " — " + activePolicyName);
            coveredAppsArea.setText(activeCoveredApps.isEmpty()
                    ? "(Reminder-only policy)"
                    : String.join("\n", activeCoveredApps));
            localStopButton.setEnabled(true);
        }
    }

    private void updateStatusBadge(String text, Color bg) {
        statusBadge.setText(text);
        statusBadge.setBackground(bg);
    }

    private void log(String message) {
        String line = "[" + LocalTime.now().format(LOG_TIME) + "] " + message + "\n";
        SwingUtilities.invokeLater(() -> {
            activityLog.append(line);
            activityLog.setCaretPosition(activityLog.getDocument().getLength());
        });
    }

    // ---- UI Helpers ----

    private JPanel createCard(String title) {
        JPanel panel = new JPanel();
        panel.setBackground(new Color(30, 41, 59));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(new Color(51, 65, 85)),
                        title,
                        0, 0,
                        new Font("SansSerif", Font.BOLD, 12),
                        new Color(148, 163, 184)
                ),
                new EmptyBorder(8, 10, 8, 10)
        ));
        return panel;
    }

    private JLabel styledLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(new Color(203, 213, 225));
        l.setFont(new Font("SansSerif", Font.PLAIN, 12));
        return l;
    }

    private void styleButton(JButton btn, Color bg) {
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setBorderPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    private void configureReadOnlyArea(JTextArea area, String initial) {
        area.setEditable(false);
        area.setText(initial);
        area.setBackground(new Color(15, 23, 42));
        area.setForeground(new Color(226, 232, 240));
        area.setFont(new Font("SansSerif", Font.PLAIN, 12));
        area.setBorder(new EmptyBorder(4, 6, 4, 6));
    }

    // ---- Lightweight zero-dependency JSON & string helpers ----

    private static String normalizeUrl(String url) {
        String u = url == null ? "http://localhost:8080" : url.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String defaultHostName() {
        try {
            return InetAddress.getLocalHost().getHostName() + " (Windows)";
        } catch (Exception e) {
            return "Windows Desktop";
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String extractJsonString(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : "";
    }

    private static Long extractJsonLong(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }

    private static List<String> extractJsonStringArray(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
        if (!m.find()) return List.of();
        String inside = m.group(1).trim();
        if (inside.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        Matcher item = Pattern.compile("\"([^\"]+)\"").matcher(inside);
        while (item.find()) {
            out.add(item.group(1));
        }
        return out;
    }

    private static List<String> splitCsv(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new FocusCompanionApp().setVisible(true);
        });
    }
}
