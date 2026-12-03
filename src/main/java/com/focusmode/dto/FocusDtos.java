package com.focusmode.dto;

import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.FocusActionType;
import com.focusmode.entity.FocusPolicy;
import com.focusmode.entity.FocusSession;
import com.focusmode.entity.ProtectedApps;
import com.focusmode.entity.User;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

public final class FocusDtos {

    private FocusDtos() {
    }

    // ---- Auth DTOs ----

    public record RegisterRequest(String name, String email, String password) {}

    public record LoginRequest(String email, String password) {}

    public record UserResponse(Long id, String name, String email, String role, Instant createdAt) {
        public static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getCreatedAt());
        }
    }

    // ---- Device Pairing DTOs ----

    public record InitiatePairingRequest(String deviceName, String osName) {}

    public record ConfirmPairingRequest(String pairingCode, String deviceName, String osName, String agentVersion) {}

    public record DevicePairingResponse(
            Long id,
            String ownerEmail,
            String deviceName,
            String osName,
            String agentVersion,
            String status,
            String pairingCode,
            Instant pairingCodeExpiresAt,
            Instant pairedAt,
            Instant lastHeartbeatAt,
            boolean online
    ) {
        public static DevicePairingResponse from(DevicePairing d, boolean includeCode) {
            return new DevicePairingResponse(
                    d.getId(),
                    d.getUser() != null ? d.getUser().getEmail() : null,
                    d.getDeviceName(),
                    d.getOsName(),
                    d.getAgentVersion(),
                    d.getStatus().name(),
                    includeCode ? d.getPairingCode() : null,
                    includeCode ? d.getPairingCodeExpiresAt() : null,
                    d.getPairedAt(),
                    d.getLastHeartbeatAt(),
                    d.isOnline()
            );
        }
    }

    public record PairingConfirmationResponse(
            Long deviceId,
            String deviceName,
            String osName,
            String deviceToken,
            String userEmail,
            Instant pairedAt
    ) {}

    // ---- Focus Policy DTOs ----

    public record ActionInfo(String code, String label, String description) {
        public static ActionInfo from(FocusActionType type) {
            return new ActionInfo(type.name(), type.getLabel(), type.getDescription());
        }
    }

    public record PolicyRequest(
            String name,
            String description,
            List<String> coveredApps,
            List<String> consentedActions,
            Integer defaultDurationMinutes,
            Integer maxDurationMinutes,
            Integer reminderIntervalMinutes,
            Boolean active
    ) {}

    public record PolicyResponse(
            Long id,
            String name,
            String description,
            List<String> coveredApps,
            List<String> protectedApps,
            List<ActionInfo> consentedActions,
            int defaultDurationMinutes,
            int maxDurationMinutes,
            int reminderIntervalMinutes,
            boolean active,
            String createdByEmail
    ) {
        public static PolicyResponse from(FocusPolicy p) {
            return new PolicyResponse(
                    p.getId(),
                    p.getName(),
                    p.getDescription(),
                    p.getCoveredAppsList(),
                    ProtectedApps.ALWAYS_ACCESSIBLE,
                    p.getConsentedActionsList().stream().map(ActionInfo::from).toList(),
                    p.getDefaultDurationMinutes(),
                    p.getMaxDurationMinutes(),
                    p.getReminderIntervalMinutes(),
                    p.isActive(),
                    p.getCreatedByEmail()
            );
        }
    }

    // ---- Focus Session DTOs ----

    public record StartSessionRequest(
            Long deviceId,
            Long policyId,
            Integer durationMinutes,
            boolean consentAccepted
    ) {}

    public record StopSessionRequest(
            String stoppedBy,
            String reason,
            Boolean restoredNormally
    ) {}

    public record FocusSessionResponse(
            Long id,
            String userEmail,
            Long deviceId,
            String deviceName,
            String deviceOs,
            boolean deviceOnline,
            Long policyId,
            String policyName,
            String status,
            int durationMinutes,
            long remainingSeconds,
            Instant startedAt,
            Instant expiresAt,
            Instant endedAt,
            String stoppedBy,
            String stopReason,
            Instant connectionLostAt,
            Instant recoveredAt,
            boolean restoredNormally,
            List<String> coveredApps,
            List<String> protectedApps,
            List<String> appliedActions,
            int reminderIntervalMinutes
    ) {
        public static FocusSessionResponse from(FocusSession s) {
            long remaining = 0L;
            if (s.getStatus() == FocusSession.SessionStatus.ACTIVE && s.getExpiresAt() != null) {
                remaining = Math.max(0L, Duration.between(Instant.now(), s.getExpiresAt()).getSeconds());
            }
            List<String> covered = s.getCoveredAppsSnapshot() != null && !s.getCoveredAppsSnapshot().isBlank()
                    ? Arrays.stream(s.getCoveredAppsSnapshot().split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList()
                    : s.getPolicy().getCoveredAppsList();
            List<String> actions = s.getAppliedActionsSnapshot() != null && !s.getAppliedActionsSnapshot().isBlank()
                    ? Arrays.stream(s.getAppliedActionsSnapshot().split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList()
                    : s.getPolicy().getConsentedActionsList().stream().map(Enum::name).toList();

            return new FocusSessionResponse(
                    s.getId(),
                    s.getUser().getEmail(),
                    s.getDevicePairing().getId(),
                    s.getDevicePairing().getDeviceName(),
                    s.getDevicePairing().getOsName(),
                    s.getDevicePairing().isOnline(),
                    s.getPolicy().getId(),
                    s.getPolicy().getName(),
                    s.getStatus().name(),
                    s.getDurationMinutes(),
                    remaining,
                    s.getStartedAt(),
                    s.getExpiresAt(),
                    s.getEndedAt(),
                    s.getStoppedBy(),
                    s.getStopReason(),
                    s.getConnectionLostAt(),
                    s.getRecoveredAt(),
                    s.isRestoredNormally(),
                    covered,
                    ProtectedApps.ALWAYS_ACCESSIBLE,
                    actions,
                    s.getPolicy().getReminderIntervalMinutes()
            );
        }
    }

    // ---- Companion Sync & Recovery DTOs ----

    public record CompanionHeartbeatRequest(
            String agentVersion,
            Long activeSessionId,
            boolean windowsCurrentlyHidden
    ) {}

    public record CompanionHeartbeatResponse(
            String serverTime,
            Long deviceId,
            String deviceName,
            boolean paired,
            FocusSessionResponse activeSession,
            boolean shouldRestoreNormalOperation
    ) {}

    public record CompanionRecoveryRequest(
            Long sessionId,
            String offlineAction, // "STOPPED_LOCALLY" or "EXPIRED_OFFLINE"
            String reason,
            boolean restoredNormally
    ) {}

    // ---- Admin Overview DTO ----

    public record AdminOverviewResponse(
            long totalUsers,
            long totalPairedDevices,
            long onlineDevices,
            long activeSessions,
            long totalSessions,
            List<UserResponse> users,
            List<DevicePairingResponse> devices,
            List<FocusSessionResponse> recentSessions
    ) {}
}
