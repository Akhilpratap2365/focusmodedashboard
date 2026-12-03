package com.focusmode.service;

import com.focusmode.dto.FocusDtos.*;
import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.DevicePairing.PairingStatus;
import com.focusmode.entity.FocusPolicy;
import com.focusmode.entity.FocusSession;
import com.focusmode.entity.FocusSession.SessionStatus;
import com.focusmode.entity.User;
import com.focusmode.repository.DevicePairingRepository;
import com.focusmode.repository.FocusPolicyRepository;
import com.focusmode.repository.FocusSessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class FocusSessionService {

    private final FocusSessionRepository sessionRepository;
    private final DevicePairingRepository devicePairingRepository;
    private final FocusPolicyRepository policyRepository;
    private final DevicePairingService devicePairingService;
    private final SessionEventBroker eventBroker;

    public FocusSessionService(FocusSessionRepository sessionRepository,
                               DevicePairingRepository devicePairingRepository,
                               FocusPolicyRepository policyRepository,
                               DevicePairingService devicePairingService,
                               SessionEventBroker eventBroker) {
        this.sessionRepository = sessionRepository;
        this.devicePairingRepository = devicePairingRepository;
        this.policyRepository = policyRepository;
        this.devicePairingService = devicePairingService;
        this.eventBroker = eventBroker;
    }

    @Transactional
    public FocusSessionResponse startSession(User user, StartSessionRequest req) {
        if (req == null || !req.consentAccepted()) {
            throw new IllegalArgumentException("Explicit voluntary consent is required before starting a focus session");
        }
        if (req.deviceId() == null) {
            throw new IllegalArgumentException("A paired desktop device must be selected");
        }
        if (req.policyId() == null) {
            throw new IllegalArgumentException("A focus policy must be selected");
        }

        DevicePairing device = devicePairingRepository.findByIdAndUser(req.deviceId(), user)
                .orElseThrow(() -> new IllegalArgumentException("Selected paired device not found"));
        if (device.getStatus() != PairingStatus.PAIRED) {
            throw new IllegalStateException("Device must be explicitly paired before starting a focus session");
        }

        FocusPolicy policy = policyRepository.findById(req.policyId())
                .orElseThrow(() -> new IllegalArgumentException("Focus policy not found"));
        if (!policy.isActive()) {
            throw new IllegalStateException("Selected focus policy is inactive");
        }

        int duration = req.durationMinutes() != null ? req.durationMinutes() : policy.getDefaultDurationMinutes();
        if (duration < 1 || duration > policy.getMaxDurationMinutes()) {
            throw new IllegalArgumentException(
                    "Session duration must be between 1 and " + policy.getMaxDurationMinutes() + " minutes for this policy"
            );
        }

        // Prevent overlapping active sessions for the same user
        Optional<FocusSession> existing = sessionRepository
                .findFirstByUserAndStatusOrderByStartedAtDesc(user, SessionStatus.ACTIVE);
        if (existing.isPresent()) {
            FocusSession active = existing.get();
            if (active.getExpiresAt().isBefore(Instant.now())) {
                expireSessionInternal(active);
            } else {
                throw new IllegalStateException("You already have an active focus session (ID #" + active.getId() + "). Stop it first.");
            }
        }

        Instant now = Instant.now();
        FocusSession session = new FocusSession();
        session.setUser(user);
        session.setDevicePairing(device);
        session.setPolicy(policy);
        session.setStatus(SessionStatus.ACTIVE);
        session.setDurationMinutes(duration);
        session.setStartedAt(now);
        session.setExpiresAt(now.plusSeconds(duration * 60L));
        session.setRestoredNormally(false);
        session.setCoveredAppsSnapshot(policy.getCoveredApps());
        session.setAppliedActionsSnapshot(policy.getConsentedActions());

        FocusSession saved = sessionRepository.save(session);
        FocusSessionResponse dto = FocusSessionResponse.from(saved);
        eventBroker.publish(user.getId(), "session_started", dto);
        return dto;
    }

    /**
     * Stops a focus session. Can be invoked either by the authenticated browser user
     * OR by the paired desktop companion via X-Device-Token (local stop control).
     */
    @Transactional
    public FocusSessionResponse stopSession(Long sessionId,
                                            User authenticatedUser,
                                            String deviceToken,
                                            StopSessionRequest req) {
        FocusSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Focus session not found: " + sessionId));

        boolean isLocalCompanion = false;
        if (deviceToken != null && !deviceToken.isBlank()) {
            DevicePairing pairedDevice = devicePairingService.requirePairedDeviceByToken(deviceToken);
            if (!session.getDevicePairing().getId().equals(pairedDevice.getId())) {
                throw new SecurityException("This device is not paired to the requested focus session");
            }
            isLocalCompanion = true;
            devicePairingService.recordHeartbeat(pairedDevice, null);
        } else if (authenticatedUser != null) {
            boolean isAdmin = "ADMIN".equalsIgnoreCase(authenticatedUser.getRole());
            if (!isAdmin && !session.getUser().getId().equals(authenticatedUser.getId())) {
                throw new SecurityException("You do not have permission to stop this focus session");
            }
        } else {
            throw new SecurityException("Authentication or valid X-Device-Token is required to stop a session");
        }

        if (session.getStatus() != SessionStatus.ACTIVE) {
            // Idempotent return if already stopped/expired
            return FocusSessionResponse.from(session);
        }

        Instant now = Instant.now();
        boolean locallyStopped = isLocalCompanion
                || (req != null && "LOCAL_COMPANION".equalsIgnoreCase(req.stoppedBy()));

        session.setStatus(locallyStopped ? SessionStatus.STOPPED_LOCALLY : SessionStatus.STOPPED_BY_USER);
        session.setEndedAt(now);
        session.setStoppedBy(locallyStopped ? "LOCAL_COMPANION" : "BROWSER_DASHBOARD");
        session.setStopReason(req != null && req.reason() != null && !req.reason().isBlank()
                ? req.reason().trim()
                : (locallyStopped ? "Stopped locally from desktop companion" : "Stopped from browser dashboard"));
        session.setRestoredNormally(req == null || req.restoredNormally() == null || req.restoredNormally());

        FocusSession saved = sessionRepository.save(session);
        FocusSessionResponse dto = FocusSessionResponse.from(saved);
        eventBroker.publish(saved.getUser().getId(), "session_stopped", dto);
        return dto;
    }

    @Transactional
    public Optional<FocusSessionResponse> getActiveForUser(User user) {
        Optional<FocusSession> opt = sessionRepository
                .findFirstByUserAndStatusOrderByStartedAtDesc(user, SessionStatus.ACTIVE);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        FocusSession active = opt.get();
        if (active.getExpiresAt().isBefore(Instant.now())) {
            expireSessionInternal(active);
            return Optional.empty();
        }
        return Optional.of(FocusSessionResponse.from(active));
    }

    @Transactional(readOnly = true)
    public List<FocusSessionResponse> getHistoryForUser(User user, boolean allScope) {
        List<FocusSession> sessions = (allScope && "ADMIN".equalsIgnoreCase(user.getRole()))
                ? sessionRepository.findAllByOrderByStartedAtDesc()
                : sessionRepository.findByUserOrderByStartedAtDesc(user);
        return sessions.stream().map(FocusSessionResponse::from).toList();
    }

    /**
     * Called periodically by the paired desktop companion to report liveness,
     * detect reconnection after connection loss, and fetch the active session.
     */
    @Transactional
    public CompanionHeartbeatResponse handleCompanionHeartbeat(String deviceToken, CompanionHeartbeatRequest req) {
        DevicePairing device = devicePairingService.requirePairedDeviceByToken(deviceToken);
        devicePairingService.recordHeartbeat(device, req != null ? req.agentVersion() : null);

        Optional<FocusSession> activeOpt = sessionRepository
                .findFirstByDevicePairingAndStatusOrderByStartedAtDesc(device, SessionStatus.ACTIVE);

        FocusSessionResponse activeDto = null;
        boolean shouldRestore = false;

        if (activeOpt.isPresent()) {
            FocusSession active = activeOpt.get();
            if (active.getExpiresAt().isBefore(Instant.now())) {
                expireSessionInternal(active);
                shouldRestore = true;
            } else {
                // If connection was previously marked lost, record clean recovery
                if (active.getConnectionLostAt() != null && active.getRecoveredAt() == null) {
                    active.setRecoveredAt(Instant.now());
                    sessionRepository.save(active);
                    eventBroker.publish(active.getUser().getId(), "session_recovered", FocusSessionResponse.from(active));
                }
                activeDto = FocusSessionResponse.from(active);
            }
        } else if (req != null && (req.windowsCurrentlyHidden() || req.activeSessionId() != null)) {
            // Browser stopped or session expired while companion was polling -> tell companion to restore immediately
            shouldRestore = true;
        }

        eventBroker.publish(device.getUser().getId(), "device_heartbeat", DevicePairingResponse.from(device, false));

        return new CompanionHeartbeatResponse(
                Instant.now().toString(),
                device.getId(),
                device.getDeviceName(),
                true,
                activeDto,
                shouldRestore
        );
    }

    /**
     * Reconciles a session that was stopped locally or expired while the companion
     * had lost connectivity to the Spring Boot backend.
     */
    @Transactional
    public FocusSessionResponse handleOfflineRecovery(String deviceToken, CompanionRecoveryRequest req) {
        DevicePairing device = devicePairingService.requirePairedDeviceByToken(deviceToken);
        devicePairingService.recordHeartbeat(device, null);

        if (req == null || req.sessionId() == null) {
            throw new IllegalArgumentException("Session ID is required for offline recovery");
        }
        FocusSession session = sessionRepository.findById(req.sessionId())
                .orElseThrow(() -> new IllegalArgumentException("Focus session not found: " + req.sessionId()));
        if (!session.getDevicePairing().getId().equals(device.getId())) {
            throw new SecurityException("Device is not paired to this focus session");
        }

        Instant now = Instant.now();
        if (session.getConnectionLostAt() == null) {
            session.setConnectionLostAt(now.minusSeconds(15));
        }
        session.setRecoveredAt(now);

        if (session.getStatus() == SessionStatus.ACTIVE) {
            if ("STOPPED_LOCALLY".equalsIgnoreCase(req.offlineAction())) {
                session.setStatus(SessionStatus.STOPPED_LOCALLY);
                session.setStoppedBy("LOCAL_COMPANION_OFFLINE");
                session.setStopReason(req.reason() != null && !req.reason().isBlank()
                        ? req.reason().trim()
                        : "Stopped locally during connection loss and synced upon reconnection");
            } else {
                session.setStatus(SessionStatus.RECOVERED);
                session.setStoppedBy("COMPANION_RECOVERY");
                session.setStopReason(req.reason() != null && !req.reason().isBlank()
                        ? req.reason().trim()
                        : "Session expired during connection loss; normal operation restored locally");
            }
            session.setEndedAt(now);
            session.setRestoredNormally(req.restoredNormally());
        } else {
            session.setRestoredNormally(true);
        }

        FocusSession saved = sessionRepository.save(session);
        FocusSessionResponse dto = FocusSessionResponse.from(saved);
        eventBroker.publish(saved.getUser().getId(), "session_recovered", dto);
        return dto;
    }

    /**
     * Background sweep every 5 seconds to:
     * 1. Auto-expire timed focus sessions when expiresAt is reached.
     * 2. Detect companion connection loss (> 20s without heartbeat) on active sessions.
     */
    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void monitorActiveSessions() {
        Instant now = Instant.now();

        List<FocusSession> expired = sessionRepository.findByStatusAndExpiresAtBefore(SessionStatus.ACTIVE, now);
        for (FocusSession session : expired) {
            expireSessionInternal(session);
        }

        List<FocusSession> stillActive = sessionRepository.findByStatus(SessionStatus.ACTIVE);
        for (FocusSession session : stillActive) {
            DevicePairing device = session.getDevicePairing();
            if (!device.isOnline() && session.getConnectionLostAt() == null) {
                session.setConnectionLostAt(now);
                sessionRepository.save(session);
                eventBroker.publish(session.getUser().getId(), "connection_lost", FocusSessionResponse.from(session));
            }
        }
    }

    private void expireSessionInternal(FocusSession session) {
        session.setStatus(SessionStatus.EXPIRED);
        session.setEndedAt(Instant.now());
        session.setStoppedBy("AUTO_EXPIRY");
        session.setStopReason("Timed focus session reached expiry; normal operation restored");
        session.setRestoredNormally(true);
        FocusSession saved = sessionRepository.save(session);
        eventBroker.publish(saved.getUser().getId(), "session_expired", FocusSessionResponse.from(saved));
    }
}
