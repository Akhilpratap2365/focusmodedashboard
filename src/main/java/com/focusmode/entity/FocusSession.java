package com.focusmode.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "focus_sessions")
public class FocusSession {

    public enum SessionStatus {
        ACTIVE,
        STOPPED_BY_USER,
        STOPPED_LOCALLY,
        EXPIRED,
        RECOVERED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_pairing_id", nullable = false)
    private DevicePairing devicePairing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "focus_policy_id", nullable = false)
    private FocusPolicy policy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SessionStatus status = SessionStatus.ACTIVE;

    @Column(nullable = false)
    private int durationMinutes;

    @Column(nullable = false)
    private Instant startedAt;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant endedAt;

    @Column(length = 40)
    private String stoppedBy;

    @Column(length = 300)
    private String stopReason;

    private Instant connectionLostAt;

    private Instant recoveredAt;

    @Column(nullable = false)
    private boolean restoredNormally = false;

    @Column(length = 1000)
    private String coveredAppsSnapshot;

    @Column(length = 500)
    private String appliedActionsSnapshot;

    public FocusSession() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public DevicePairing getDevicePairing() {
        return devicePairing;
    }

    public void setDevicePairing(DevicePairing devicePairing) {
        this.devicePairing = devicePairing;
    }

    public FocusPolicy getPolicy() {
        return policy;
    }

    public void setPolicy(FocusPolicy policy) {
        this.policy = policy;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public String getStoppedBy() {
        return stoppedBy;
    }

    public void setStoppedBy(String stoppedBy) {
        this.stoppedBy = stoppedBy;
    }

    public String getStopReason() {
        return stopReason;
    }

    public void setStopReason(String stopReason) {
        this.stopReason = stopReason;
    }

    public Instant getConnectionLostAt() {
        return connectionLostAt;
    }

    public void setConnectionLostAt(Instant connectionLostAt) {
        this.connectionLostAt = connectionLostAt;
    }

    public Instant getRecoveredAt() {
        return recoveredAt;
    }

    public void setRecoveredAt(Instant recoveredAt) {
        this.recoveredAt = recoveredAt;
    }

    public boolean isRestoredNormally() {
        return restoredNormally;
    }

    public void setRestoredNormally(boolean restoredNormally) {
        this.restoredNormally = restoredNormally;
    }

    public String getCoveredAppsSnapshot() {
        return coveredAppsSnapshot;
    }

    public void setCoveredAppsSnapshot(String coveredAppsSnapshot) {
        this.coveredAppsSnapshot = coveredAppsSnapshot;
    }

    public String getAppliedActionsSnapshot() {
        return appliedActionsSnapshot;
    }

    public void setAppliedActionsSnapshot(String appliedActionsSnapshot) {
        this.appliedActionsSnapshot = appliedActionsSnapshot;
    }
}
