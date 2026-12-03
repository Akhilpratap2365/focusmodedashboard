package com.focusmode.service;

import com.focusmode.dto.FocusDtos.ConfirmPairingRequest;
import com.focusmode.dto.FocusDtos.DevicePairingResponse;
import com.focusmode.dto.FocusDtos.InitiatePairingRequest;
import com.focusmode.dto.FocusDtos.PairingConfirmationResponse;
import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.DevicePairing.PairingStatus;
import com.focusmode.entity.User;
import com.focusmode.repository.DevicePairingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class DevicePairingService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long CODE_TTL_SECONDS = 300; // 5 minutes

    private final DevicePairingRepository devicePairingRepository;
    private final SessionEventBroker eventBroker;

    public DevicePairingService(DevicePairingRepository devicePairingRepository,
                                SessionEventBroker eventBroker) {
        this.devicePairingRepository = devicePairingRepository;
        this.eventBroker = eventBroker;
    }

    /**
     * Step 1 of explicit pairing: browser dashboard generates a short-lived 6-digit
     * pairing code that the user enters in the visible desktop companion agent.
     */
    @Transactional
    public DevicePairing initiatePairing(User user, InitiatePairingRequest req) {
        DevicePairing pairing = new DevicePairing();
        pairing.setUser(user);
        pairing.setDeviceName(req != null && req.deviceName() != null && !req.deviceName().isBlank()
                ? req.deviceName().trim()
                : "Windows Desktop Companion");
        pairing.setOsName(req != null && req.osName() != null && !req.osName().isBlank()
                ? req.osName().trim()
                : "Windows 11");
        pairing.setPairingCode(generateSixDigitCode());
        pairing.setPairingCodeExpiresAt(Instant.now().plusSeconds(CODE_TTL_SECONDS));
        pairing.setStatus(PairingStatus.PENDING);
        return devicePairingRepository.save(pairing);
    }

    /**
     * Step 2 of explicit pairing: the visible desktop companion submits the 6-digit
     * code shown in the browser, confirms pairing, and receives its device token.
     */
    @Transactional
    public PairingConfirmationResponse confirmPairing(ConfirmPairingRequest req) {
        if (req == null || req.pairingCode() == null || req.pairingCode().isBlank()) {
            throw new IllegalArgumentException("Pairing code is required");
        }
        String cleanCode = req.pairingCode().trim().replaceAll("\\s+", "");
        DevicePairing pairing = devicePairingRepository
                .findByPairingCodeAndStatus(cleanCode, PairingStatus.PENDING)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or already used pairing code"));

        if (pairing.getPairingCodeExpiresAt() != null && pairing.getPairingCodeExpiresAt().isBefore(Instant.now())) {
            pairing.setStatus(PairingStatus.REVOKED);
            devicePairingRepository.save(pairing);
            throw new IllegalStateException("Pairing code has expired. Generate a new code from the dashboard.");
        }

        if (req.deviceName() != null && !req.deviceName().isBlank()) {
            pairing.setDeviceName(req.deviceName().trim());
        }
        if (req.osName() != null && !req.osName().isBlank()) {
            pairing.setOsName(req.osName().trim());
        }
        if (req.agentVersion() != null && !req.agentVersion().isBlank()) {
            pairing.setAgentVersion(req.agentVersion().trim());
        }

        Instant now = Instant.now();
        pairing.setStatus(PairingStatus.PAIRED);
        pairing.setPairingCode(null);
        pairing.setPairingCodeExpiresAt(null);
        pairing.setDeviceToken(generateDeviceToken());
        pairing.setPairedAt(now);
        pairing.setLastHeartbeatAt(now);
        DevicePairing saved = devicePairingRepository.save(pairing);

        eventBroker.publish(saved.getUser().getId(), "device_paired", DevicePairingResponse.from(saved, false));

        return new PairingConfirmationResponse(
                saved.getId(),
                saved.getDeviceName(),
                saved.getOsName(),
                saved.getDeviceToken(),
                saved.getUser().getEmail(),
                saved.getPairedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<DevicePairing> listForUser(User user) {
        return devicePairingRepository.findByUserOrderByCreatedAtDesc(user);
    }

    @Transactional
    public DevicePairing revokeDevice(User user, Long deviceId) {
        DevicePairing pairing = devicePairingRepository.findByIdAndUser(deviceId, user)
                .orElseThrow(() -> new IllegalArgumentException("Paired device not found"));
        pairing.setStatus(PairingStatus.REVOKED);
        pairing.setDeviceToken(null);
        pairing.setPairingCode(null);
        DevicePairing saved = devicePairingRepository.save(pairing);
        eventBroker.publish(user.getId(), "device_revoked", Map.of("deviceId", saved.getId()));
        return saved;
    }

    @Transactional(readOnly = true)
    public DevicePairing requirePairedDeviceByToken(String deviceToken) {
        if (deviceToken == null || deviceToken.isBlank()) {
            throw new SecurityException("Missing X-Device-Token header");
        }
        return devicePairingRepository.findByDeviceTokenAndStatus(deviceToken.trim(), PairingStatus.PAIRED)
                .orElseThrow(() -> new SecurityException("Invalid or revoked device token"));
    }

    @Transactional
    public DevicePairing recordHeartbeat(DevicePairing device, String agentVersion) {
        device.setLastHeartbeatAt(Instant.now());
        if (agentVersion != null && !agentVersion.isBlank()) {
            device.setAgentVersion(agentVersion.trim());
        }
        return devicePairingRepository.save(device);
    }

    private String generateSixDigitCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            if (devicePairingRepository.findByPairingCodeAndStatus(code, PairingStatus.PENDING).isEmpty()) {
                return code;
            }
        }
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private String generateDeviceToken() {
        byte[] bytes = new byte[36];
        RANDOM.nextBytes(bytes);
        return "fmd_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
