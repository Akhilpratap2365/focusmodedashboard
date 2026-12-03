package com.focusmode.controller;

import com.focusmode.dto.FocusDtos.FocusSessionResponse;
import com.focusmode.dto.FocusDtos.StartSessionRequest;
import com.focusmode.dto.FocusDtos.StopSessionRequest;
import com.focusmode.entity.User;
import com.focusmode.service.AuthService;
import com.focusmode.service.FocusSessionService;
import com.focusmode.service.SessionEventBroker;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/focus-sessions")
public class FocusSessionController {

    private final FocusSessionService sessionService;
    private final AuthService authService;
    private final SessionEventBroker eventBroker;

    public FocusSessionController(FocusSessionService sessionService,
                                  AuthService authService,
                                  SessionEventBroker eventBroker) {
        this.sessionService = sessionService;
        this.authService = authService;
        this.eventBroker = eventBroker;
    }

    @PostMapping
    public ResponseEntity<FocusSessionResponse> startSession(
            Principal principal,
            @RequestBody StartSessionRequest req) {
        User user = authService.requireByEmail(principal.getName());
        FocusSessionResponse created = sessionService.startSession(user, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Stops an active focus session. Supports both browser dashboard users (session/Basic auth)
     * and the local desktop companion agent (X-Device-Token header).
     */
    @PostMapping("/{id}/stop")
    public ResponseEntity<FocusSessionResponse> stopSession(
            @PathVariable Long id,
            Principal principal,
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken,
            @RequestBody(required = false) StopSessionRequest req) {
        User user = principal != null ? authService.requireByEmail(principal.getName()) : null;
        return ResponseEntity.ok(sessionService.stopSession(id, user, deviceToken, req));
    }

    @GetMapping
    public ResponseEntity<List<FocusSessionResponse>> listSessions(
            Principal principal,
            @RequestParam(defaultValue = "mine") String scope) {
        User user = authService.requireByEmail(principal.getName());
        boolean allScope = "all".equalsIgnoreCase(scope);
        return ResponseEntity.ok(sessionService.getHistoryForUser(user, allScope));
    }

    @GetMapping("/active")
    public ResponseEntity<?> getActiveSession(Principal principal) {
        User user = authService.requireByEmail(principal.getName());
        return sessionService.getActiveForUser(user)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(Map.of("active", false)));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(Principal principal) {
        User user = authService.requireByEmail(principal.getName());
        return eventBroker.subscribe(user.getId());
    }
}
