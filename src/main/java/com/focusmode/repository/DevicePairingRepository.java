package com.focusmode.repository;

import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.DevicePairing.PairingStatus;
import com.focusmode.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DevicePairingRepository extends JpaRepository<DevicePairing, Long> {

    List<DevicePairing> findByUserOrderByCreatedAtDesc(User user);

    List<DevicePairing> findByUserAndStatus(User user, PairingStatus status);

    Optional<DevicePairing> findByPairingCodeAndStatus(String pairingCode, PairingStatus status);

    Optional<DevicePairing> findByDeviceTokenAndStatus(String deviceToken, PairingStatus status);

    Optional<DevicePairing> findByIdAndUser(Long id, User user);

    List<DevicePairing> findAllByOrderByCreatedAtDesc();
}
