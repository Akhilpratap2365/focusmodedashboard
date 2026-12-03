package com.focusmode.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Entity
@Table(name = "focus_policies")
public class FocusPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(length = 500)
    private String description;

    /**
     * Comma-separated list of covered distraction desktop apps (e.g. "Discord,Spotify,Steam,Slack").
     */
    @Column(nullable = false, length = 1000)
    private String coveredApps;

    /**
     * Comma-separated list of FocusActionType names allowed in this policy.
     */
    @Column(nullable = false, length = 500)
    private String consentedActions;

    @Column(nullable = false)
    private int defaultDurationMinutes = 25;

    @Column(nullable = false)
    private int maxDurationMinutes = 120;

    @Column(nullable = false)
    private int reminderIntervalMinutes = 10;

    @Column(nullable = false)
    private boolean active = true;

    private String createdByEmail;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public FocusPolicy() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCoveredApps() {
        return coveredApps;
    }

    public void setCoveredApps(String coveredApps) {
        this.coveredApps = coveredApps;
    }

    public String getConsentedActions() {
        return consentedActions;
    }

    public void setConsentedActions(String consentedActions) {
        this.consentedActions = consentedActions;
    }

    public int getDefaultDurationMinutes() {
        return defaultDurationMinutes;
    }

    public void setDefaultDurationMinutes(int defaultDurationMinutes) {
        this.defaultDurationMinutes = defaultDurationMinutes;
    }

    public int getMaxDurationMinutes() {
        return maxDurationMinutes;
    }

    public void setMaxDurationMinutes(int maxDurationMinutes) {
        this.maxDurationMinutes = maxDurationMinutes;
    }

    public int getReminderIntervalMinutes() {
        return reminderIntervalMinutes;
    }

    public void setReminderIntervalMinutes(int reminderIntervalMinutes) {
        this.reminderIntervalMinutes = reminderIntervalMinutes;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCreatedByEmail() {
        return createdByEmail;
    }

    public void setCreatedByEmail(String createdByEmail) {
        this.createdByEmail = createdByEmail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Transient
    public List<String> getCoveredAppsList() {
        if (coveredApps == null || coveredApps.isBlank()) {
            return List.of();
        }
        return Arrays.stream(coveredApps.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    @Transient
    public List<FocusActionType> getConsentedActionsList() {
        if (consentedActions == null || consentedActions.isBlank()) {
            return List.of();
        }
        return Arrays.stream(consentedActions.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(FocusActionType::valueOf)
                .collect(Collectors.toList());
    }
}
