package com.focusmode.controller;

import com.focusmode.dto.FocusDtos.CompanionHeartbeatRequest;
import com.focusmode.dto.FocusDtos.CompanionHeartbeatResponse;
import com.focusmode.dto.FocusDtos.CompanionRecoveryRequest;
import com.focusmode.dto.FocusDtos.FocusSessionResponse;
import com.focusmode.service.FocusSessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/companion")
public class CompanionController {

    private final FocusSessionService sessionService;

    public CompanionController(FocusSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<CompanionHeartbeatResponse> heartbeat(
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken,
            @RequestBody(required = false) CompanionHeartbeatRequest req) {
        return ResponseEntity.ok(sessionService.handleCompanionHeartbeat(deviceToken, req));
    }

    @PostMapping("/sync-recovery")
    public ResponseEntity<FocusSessionResponse> syncRecovery(
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken,
            @RequestBody CompanionRecoveryRequest req) {
        return ResponseEntity.ok(sessionService.handleOfflineRecovery(deviceToken, req));
    }
}
