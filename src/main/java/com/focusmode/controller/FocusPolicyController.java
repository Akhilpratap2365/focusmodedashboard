package com.focusmode.controller;

import com.focusmode.dto.FocusDtos.ActionInfo;
import com.focusmode.dto.FocusDtos.PolicyRequest;
import com.focusmode.dto.FocusDtos.PolicyResponse;
import com.focusmode.entity.FocusActionType;
import com.focusmode.entity.FocusPolicy;
import com.focusmode.entity.ProtectedApps;
import com.focusmode.service.FocusPolicyService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/policies")
public class FocusPolicyController {

    private final FocusPolicyService policyService;

    public FocusPolicyController(FocusPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public ResponseEntity<List<PolicyResponse>> listPolicies(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        List<FocusPolicy> policies = includeInactive ? policyService.listAll() : policyService.listActive();
        return ResponseEntity.ok(policies.stream().map(PolicyResponse::from).toList());
    }

    @GetMapping("/metadata")
    public ResponseEntity<Map<String, Object>> metadata() {
        return ResponseEntity.ok(Map.of(
                "consentedActions", Arrays.stream(FocusActionType.values()).map(ActionInfo::from).toList(),
                "protectedApps", ProtectedApps.ALWAYS_ACCESSIBLE
        ));
    }

    @PostMapping
    public ResponseEntity<PolicyResponse> createPolicy(Principal principal, @RequestBody PolicyRequest req) {
        FocusPolicy created = policyService.create(req, principal.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(PolicyResponse.from(created));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PolicyResponse> updatePolicy(@PathVariable Long id, @RequestBody PolicyRequest req) {
        FocusPolicy updated = policyService.update(id, req);
        return ResponseEntity.ok(PolicyResponse.from(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deactivatePolicy(@PathVariable Long id) {
        policyService.delete(id);
        return ResponseEntity.ok(Map.of("message", "Policy deactivated"));
    }
}
