package com.focusmode.controller;

import com.focusmode.dto.FocusDtos.ConfirmPairingRequest;
import com.focusmode.dto.FocusDtos.DevicePairingResponse;
import com.focusmode.dto.FocusDtos.InitiatePairingRequest;
import com.focusmode.dto.FocusDtos.PairingConfirmationResponse;
import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.User;
import com.focusmode.service.AuthService;
import com.focusmode.service.DevicePairingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/devices")
public class DevicePairingController {

    private final DevicePairingService pairingService;
    private final AuthService authService;

    public DevicePairingController(DevicePairingService pairingService, AuthService authService) {
        this.pairingService = pairingService;
        this.authService = authService;
    }

    /**
     * Initiates explicit pairing for the authenticated user and returns a short-lived 6-digit code.
     */
    @PostMapping("/pair")
    public ResponseEntity<DevicePairingResponse> initiatePair(
            Principal principal,
            @RequestBody(required = false) InitiatePairingRequest req) {
        User user = authService.requireByEmail(principal.getName());
        DevicePairing pairing = pairingService.initiatePairing(user, req);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DevicePairingResponse.from(pairing, true));
    }

    /**
     * Completes explicit pairing when the visible desktop companion submits the 6-digit code.
     */
    @PostMapping("/pair/confirm")
    public ResponseEntity<PairingConfirmationResponse> confirmPair(@RequestBody ConfirmPairingRequest req) {
        return ResponseEntity.ok(pairingService.confirmPairing(req));
    }

    @GetMapping
    public ResponseEntity<List<DevicePairingResponse>> listDevices(Principal principal) {
        User user = authService.requireByEmail(principal.getName());
        List<DevicePairingResponse> devices = pairingService.listForUser(user).stream()
                .map(d -> DevicePairingResponse.from(d, d.getStatus() == DevicePairing.PairingStatus.PENDING))
                .toList();
        return ResponseEntity.ok(devices);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<DevicePairingResponse> revokeDevice(Principal principal, @PathVariable Long id) {
        User user = authService.requireByEmail(principal.getName());
        DevicePairing revoked = pairingService.revokeDevice(user, id);
        return ResponseEntity.ok(DevicePairingResponse.from(revoked, false));
    }
}
