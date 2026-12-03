package com.focusmode.service;

import com.focusmode.dto.FocusDtos.PolicyRequest;
import com.focusmode.entity.FocusActionType;
import com.focusmode.entity.FocusPolicy;
import com.focusmode.entity.ProtectedApps;
import com.focusmode.repository.FocusPolicyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class FocusPolicyService {

    private final FocusPolicyRepository focusPolicyRepository;

    public FocusPolicyService(FocusPolicyRepository focusPolicyRepository) {
        this.focusPolicyRepository = focusPolicyRepository;
    }

    @Transactional(readOnly = true)
    public List<FocusPolicy> listActive() {
        return focusPolicyRepository.findByActiveTrueOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<FocusPolicy> listAll() {
        return focusPolicyRepository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public FocusPolicy requireById(Long id) {
        return focusPolicyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Focus policy not found: " + id));
    }

    @Transactional
    public FocusPolicy create(PolicyRequest req, String adminEmail) {
        validateRequest(req);
        if (focusPolicyRepository.existsByNameIgnoreCase(req.name().trim())) {
            throw new IllegalArgumentException("A policy with this name already exists");
        }
        FocusPolicy policy = new FocusPolicy();
        applyRequest(policy, req);
        policy.setCreatedByEmail(adminEmail);
        return focusPolicyRepository.save(policy);
    }

    @Transactional
    public FocusPolicy update(Long id, PolicyRequest req) {
        validateRequest(req);
        FocusPolicy policy = requireById(id);
        applyRequest(policy, req);
        return focusPolicyRepository.save(policy);
    }

    @Transactional
    public void delete(Long id) {
        FocusPolicy policy = requireById(id);
        policy.setActive(false);
        focusPolicyRepository.save(policy);
    }

    private void validateRequest(PolicyRequest req) {
        if (req == null || req.name() == null || req.name().isBlank()) {
            throw new IllegalArgumentException("Policy name is required");
        }
        if (req.coveredApps() == null || req.coveredApps().isEmpty()) {
            throw new IllegalArgumentException("At least one covered distraction app must be specified");
        }
        List<String> forbidden = new ArrayList<>();
        for (String app : req.coveredApps()) {
            if (ProtectedApps.isProtected(app)) {
                forbidden.add(app.trim());
            }
        }
        if (!forbidden.isEmpty()) {
            throw new IllegalArgumentException(
                    "Protected browser, companion agent, or essential OS apps cannot be covered: " + String.join(", ", forbidden)
            );
        }
        if (req.consentedActions() == null || req.consentedActions().isEmpty()) {
            throw new IllegalArgumentException("At least one consented action is required");
        }
        for (String actionCode : req.consentedActions()) {
            try {
                FocusActionType.valueOf(actionCode.trim());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unsupported action '" + actionCode + "'. Only fixed consented actions are permitted.");
            }
        }
    }

    private void applyRequest(FocusPolicy policy, PolicyRequest req) {
        policy.setName(req.name().trim());
        policy.setDescription(req.description() != null ? req.description().trim() : "");

        Set<String> cleanApps = new LinkedHashSet<>();
        for (String app : req.coveredApps()) {
            if (app != null && !app.trim().isEmpty()) {
                cleanApps.add(app.trim());
            }
        }
        policy.setCoveredApps(String.join(",", cleanApps));

        Set<String> cleanActions = new LinkedHashSet<>();
        for (String action : req.consentedActions()) {
            cleanActions.add(FocusActionType.valueOf(action.trim()).name());
        }
        // Always include RESTORE_ON_END to guarantee normal operation is restored
        cleanActions.add(FocusActionType.RESTORE_ON_END.name());
        policy.setConsentedActions(String.join(",", cleanActions));

        int defMin = req.defaultDurationMinutes() != null ? req.defaultDurationMinutes() : 25;
        int maxMin = req.maxDurationMinutes() != null ? req.maxDurationMinutes() : 120;
        int remMin = req.reminderIntervalMinutes() != null ? req.reminderIntervalMinutes() : 10;
        if (defMin < 1 || maxMin < defMin || maxMin > 240) {
            throw new IllegalArgumentException("Invalid duration limits (must be 1..240 minutes, default <= max)");
        }
        if (remMin < 1 || remMin > 60) {
            throw new IllegalArgumentException("Reminder interval must be between 1 and 60 minutes");
        }
        policy.setDefaultDurationMinutes(defMin);
        policy.setMaxDurationMinutes(maxMin);
        policy.setReminderIntervalMinutes(remMin);
        if (req.active() != null) {
            policy.setActive(req.active());
        }
    }
}
