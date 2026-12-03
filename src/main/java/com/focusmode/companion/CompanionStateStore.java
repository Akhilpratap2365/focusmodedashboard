package com.focusmode.companion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Local disk state store (~/.focusmode/companion.properties) so the desktop companion
 * retains its pairing token, active session expiry, and pending offline recovery events
 * across network drops or agent restarts.
 */
public class CompanionStateStore {

    private final Path stateFile;
    private final Properties props = new Properties();

    public CompanionStateStore() {
        Path dir = Paths.get(System.getProperty("user.home"), ".focusmode");
        this.stateFile = dir.resolve("companion.properties");
        load();
    }

    public synchronized void load() {
        if (!Files.exists(stateFile)) {
            return;
        }
        try (InputStream in = Files.newInputStream(stateFile)) {
            props.load(in);
        } catch (IOException ignored) {
        }
    }

    public synchronized void save() {
        try {
            Files.createDirectories(stateFile.getParent());
            try (OutputStream out = Files.newOutputStream(stateFile)) {
                props.store(out, "FocusMode Desktop Companion State");
            }
        } catch (IOException ignored) {
        }
    }

    public synchronized String getServerUrl() {
        return props.getProperty("serverUrl", "http://localhost:8080");
    }

    public synchronized void setServerUrl(String url) {
        props.setProperty("serverUrl", url);
        save();
    }

    public synchronized String getDeviceToken() {
        return props.getProperty("deviceToken", "");
    }

    public synchronized String getDeviceName() {
        return props.getProperty("deviceName", "");
    }

    public synchronized String getUserEmail() {
        return props.getProperty("userEmail", "");
    }

    public synchronized void savePairing(String serverUrl, String deviceToken, String deviceName, String userEmail) {
        props.setProperty("serverUrl", serverUrl);
        props.setProperty("deviceToken", deviceToken);
        props.setProperty("deviceName", deviceName);
        props.setProperty("userEmail", userEmail != null ? userEmail : "");
        save();
    }

    public synchronized void clearPairing() {
        props.remove("deviceToken");
        props.remove("userEmail");
        clearActiveSession();
        clearPendingRecovery();
        save();
    }

    public synchronized void saveActiveSession(long sessionId, long expiresAtEpochSec, String policyName,
                                               String coveredAppsCsv, String appliedActionsCsv) {
        props.setProperty("activeSessionId", String.valueOf(sessionId));
        props.setProperty("activeExpiresAt", String.valueOf(expiresAtEpochSec));
        props.setProperty("activePolicyName", policyName != null ? policyName : "");
        props.setProperty("activeCoveredApps", coveredAppsCsv != null ? coveredAppsCsv : "");
        props.setProperty("activeAppliedActions", appliedActionsCsv != null ? appliedActionsCsv : "");
        save();
    }

    public synchronized Long getActiveSessionId() {
        String v = props.getProperty("activeSessionId");
        if (v == null || v.isBlank()) return null;
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public synchronized long getActiveExpiresAt() {
        String v = props.getProperty("activeExpiresAt", "0");
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    public synchronized String getActivePolicyName() {
        return props.getProperty("activePolicyName", "");
    }

    public synchronized String getActiveCoveredApps() {
        return props.getProperty("activeCoveredApps", "");
    }

    public synchronized String getActiveAppliedActions() {
        return props.getProperty("activeAppliedActions", "");
    }

    public synchronized void clearActiveSession() {
        props.remove("activeSessionId");
        props.remove("activeExpiresAt");
        props.remove("activePolicyName");
        props.remove("activeCoveredApps");
        props.remove("activeAppliedActions");
        save();
    }

    public synchronized void savePendingRecovery(long sessionId, String offlineAction, String reason) {
        props.setProperty("pendingRecoverySessionId", String.valueOf(sessionId));
        props.setProperty("pendingRecoveryAction", offlineAction);
        props.setProperty("pendingRecoveryReason", reason);
        save();
    }

    public synchronized Long getPendingRecoverySessionId() {
        String v = props.getProperty("pendingRecoverySessionId");
        if (v == null || v.isBlank()) return null;
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public synchronized String getPendingRecoveryAction() {
        return props.getProperty("pendingRecoveryAction", "STOPPED_LOCALLY");
    }

    public synchronized String getPendingRecoveryReason() {
        return props.getProperty("pendingRecoveryReason", "Restored locally during connection loss");
    }

    public synchronized void clearPendingRecovery() {
        props.remove("pendingRecoverySessionId");
        props.remove("pendingRecoveryAction");
        props.remove("pendingRecoveryReason");
        save();
    }
}
