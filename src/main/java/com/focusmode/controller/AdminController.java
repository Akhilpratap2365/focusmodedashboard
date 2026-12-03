package com.focusmode.controller;

import com.focusmode.dto.FocusDtos.*;
import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.FocusSession;
import com.focusmode.repository.DevicePairingRepository;
import com.focusmode.repository.FocusSessionRepository;
import com.focusmode.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final DevicePairingRepository devicePairingRepository;
    private final FocusSessionRepository sessionRepository;

    public AdminController(UserRepository userRepository,
                           DevicePairingRepository devicePairingRepository,
                           FocusSessionRepository sessionRepository) {
        this.userRepository = userRepository;
        this.devicePairingRepository = devicePairingRepository;
        this.sessionRepository = sessionRepository;
    }

    @GetMapping("/overview")
    @Transactional(readOnly = true)
    public ResponseEntity<AdminOverviewResponse> overview() {
        List<UserResponse> users = userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();

        List<DevicePairing> allDevices = devicePairingRepository.findAllByOrderByCreatedAtDesc();
        long pairedCount = allDevices.stream()
                .filter(d -> d.getStatus() == DevicePairing.PairingStatus.PAIRED)
                .count();
        long onlineCount = allDevices.stream()
                .filter(DevicePairing::isOnline)
                .count();

        List<FocusSession> allSessions = sessionRepository.findAllByOrderByStartedAtDesc();
        long activeCount = allSessions.stream()
                .filter(s -> s.getStatus() == FocusSession.SessionStatus.ACTIVE)
                .count();

        return ResponseEntity.ok(new AdminOverviewResponse(
                users.size(),
                pairedCount,
                onlineCount,
                activeCount,
                allSessions.size(),
                users,
                allDevices.stream().map(d -> DevicePairingResponse.from(d, false)).toList(),
                allSessions.stream().limit(25).map(FocusSessionResponse::from).toList()
        ));
    }
}
