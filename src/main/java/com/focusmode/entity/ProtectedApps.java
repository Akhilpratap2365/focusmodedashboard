package com.focusmode.entity;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Essential browsers, the Focus Mode companion agent itself, and core Windows OS
 * utilities that MUST remain accessible at all times and can never be added to
 * a distraction policy.
 */
public final class ProtectedApps {

    private ProtectedApps() {
    }

    public static final List<String> ALWAYS_ACCESSIBLE = List.of(
            "Chrome (Browser)",
            "Edge (Browser)",
            "Firefox (Browser)",
            "Brave (Browser)",
            "FocusCompanion (Agent)",
            "Windows Explorer (OS)",
            "Task Manager (OS)",
            "Windows Settings (OS)"
    );

    public static final Set<String> PROTECTED_PROCESS_KEYS = Set.of(
            "chrome",
            "msedge",
            "edge",
            "firefox",
            "brave",
            "opera",
            "vivaldi",
            "java",
            "javaw",
            "focuscompanion",
            "focusmode",
            "explorer",
            "taskmgr",
            "taskmanager",
            "systemsettings",
            "settings",
            "shellexperiencehost",
            "searchhost",
            "startmenuexperiencehost",
            "dwm",
            "winlogon",
            "csrss",
            "lsass",
            "services",
            "ctfmon",
            "cmd",
            "powershell",
            "windowsterminal"
    );

    public static boolean isProtected(String appName) {
        if (appName == null || appName.isBlank()) {
            return false;
        }
        String normalized = appName.trim()
                .toLowerCase(Locale.ROOT)
                .replace(".exe", "")
                .replaceAll("[^a-z0-9]", "");
        return PROTECTED_PROCESS_KEYS.contains(normalized);
    }
}
