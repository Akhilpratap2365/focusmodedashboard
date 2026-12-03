package com.focusmode.entity;

/**
 * Fixed set of voluntary, reversible, user-consented actions that the desktop
 * companion is permitted to perform during an active focus session.
 */
public enum FocusActionType {
    MINIMIZE_DISTRACTIONS(
            "Minimize Covered Distraction Windows",
            "Gently minimizes open windows of covered distraction apps without closing or killing them."
    ),
    SHOW_REMINDER_BANNER(
            "Show Gentle Focus Reminder",
            "Displays a periodic non-blocking reminder inside the visible companion window."
    ),
    RESTORE_ON_END(
            "Restore Windows on Stop or Expiry",
            "Automatically restores previously minimized windows when the session ends or is stopped locally."
    );

    private final String label;
    private final String description;

    FocusActionType(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }
}
