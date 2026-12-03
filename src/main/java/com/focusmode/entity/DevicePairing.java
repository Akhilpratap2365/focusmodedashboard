package com.focusmode.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "device_pairings")
public class DevicePairing {

    public enum PairingStatus {
        PENDING,
        PAIRED,
        REVOKED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String deviceName;

    @Column(nullable = false)
    private String osName = "Windows 11";

    @Column(nullable = false)
    private String agentVersion = "1.0.0";

    @Column(unique = true, length = 16)
    private String pairingCode;

    private Instant pairingCodeExpiresAt;

    @Column(unique = true, length = 128)
    private String deviceToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PairingStatus status = PairingStatus.PENDING;

    private Instant pairedAt;

    private Instant lastHeartbeatAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public DevicePairing() {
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

    public String getDeviceName() {
        return deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    public String getOsName() {
        return osName;
    }

    public void setOsName(String osName) {
        this.osName = osName;
    }

    public String getAgentVersion() {
        return agentVersion;
    }

    public void setAgentVersion(String agentVersion) {
        this.agentVersion = agentVersion;
    }

    public String getPairingCode() {
        return pairingCode;
    }

    public void setPairingCode(String pairingCode) {
        this.pairingCode = pairingCode;
    }

    public Instant getPairingCodeExpiresAt() {
        return pairingCodeExpiresAt;
    }

    public void setPairingCodeExpiresAt(Instant pairingCodeExpiresAt) {
        this.pairingCodeExpiresAt = pairingCodeExpiresAt;
    }

    public String getDeviceToken() {
        return deviceToken;
    }

    public void setDeviceToken(String deviceToken) {
        this.deviceToken = deviceToken;
    }

    public PairingStatus getStatus() {
        return status;
    }

    public void setStatus(PairingStatus status) {
        this.status = status;
    }

    public Instant getPairedAt() {
        return pairedAt;
    }

    public void setPairedAt(Instant pairedAt) {
        this.pairedAt = pairedAt;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void setLastHeartbeatAt(Instant lastHeartbeatAt) {
        this.lastHeartbeatAt = lastHeartbeatAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Transient
    public boolean isOnline() {
        if (status != PairingStatus.PAIRED || lastHeartbeatAt == null) {
            return false;
        }
        return lastHeartbeatAt.isAfter(Instant.now().minusSeconds(20));
    }
}
