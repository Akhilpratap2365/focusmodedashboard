package com.focusmode;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FocusModeDashboardApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fullDemoLifecycle_pairStartStopLocallyAndRecover() throws Exception {
        // 1. Role check: normal USER cannot access Admin overview
        mockMvc.perform(get("/api/admin/overview")
                        .with(httpBasic("user@focusmode.local", "user123")))
                .andExpect(status().isForbidden());

        // 2. Admin protected-app guardrail: attempting to cover Chrome must be rejected
        mockMvc.perform(post("/api/policies")
                        .with(httpBasic("admin@focusmode.local", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Invalid Browser Block",
                                  "description": "Should be blocked by server guardrail",
                                  "coveredApps": ["Chrome", "Discord"],
                                  "consentedActions": ["MINIMIZE_DISTRACTIONS"],
                                  "defaultDurationMinutes": 25,
                                  "maxDurationMinutes": 60,
                                  "reminderIntervalMinutes": 10
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Protected")));

        // 3. Explicit pairing step 1: User generates 6-digit pairing code
        MvcResult pairInit = mockMvc.perform(post("/api/devices/pair")
                        .with(httpBasic("user@focusmode.local", "user123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceName":"Akhil Windows PC","osName":"Windows 11"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String pairInitBody = pairInit.getResponse().getContentAsString();
        String code = extractString(pairInitBody, "pairingCode");
        Long deviceId = extractLong(pairInitBody, "id");
        assertThat(code).hasSize(6);

        // 4. Explicit pairing step 2: Companion confirms 6-digit code and gets X-Device-Token
        MvcResult confirmRes = mockMvc.perform(post("/api/devices/pair/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pairingCode":"%s","deviceName":"Akhil Windows PC","osName":"Windows 11","agentVersion":"1.0.0"}
                                """.formatted(code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceToken").isNotEmpty())
                .andReturn();

        String deviceToken = extractString(confirmRes.getResponse().getContentAsString(), "deviceToken");

        // Fetch seeded policies
        MvcResult policiesRes = mockMvc.perform(get("/api/policies")
                        .with(httpBasic("user@focusmode.local", "user123")))
                .andExpect(status().isOk())
                .andReturn();
        Long policyId = extractLong(policiesRes.getResponse().getContentAsString(), "id");

        // 5. Consent enforcement: cannot start without consentAccepted=true
        mockMvc.perform(post("/api/focus-sessions")
                        .with(httpBasic("user@focusmode.local", "user123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":%d,"policyId":%d,"durationMinutes":15,"consentAccepted":false}
                                """.formatted(deviceId, policyId)))
                .andExpect(status().isBadRequest());

        // 6. Start voluntary timed focus session
        MvcResult startRes = mockMvc.perform(post("/api/focus-sessions")
                        .with(httpBasic("user@focusmode.local", "user123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":%d,"policyId":%d,"durationMinutes":15,"consentAccepted":true}
                                """.formatted(deviceId, policyId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.restoredNormally").value(false))
                .andReturn();

        Long sessionId = extractLong(startRes.getResponse().getContentAsString(), "id");

        // 7. Companion heartbeat receives the active session
        mockMvc.perform(post("/api/companion/heartbeat")
                        .header("X-Device-Token", deviceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agentVersion":"1.0.0","activeSessionId":null,"windowsCurrentlyHidden":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paired").value(true))
                .andExpect(jsonPath("$.activeSession.id").value(sessionId));

        // 8. Local stop control from companion restores normal operation
        mockMvc.perform(post("/api/focus-sessions/" + sessionId + "/stop")
                        .header("X-Device-Token", deviceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"stoppedBy":"LOCAL_COMPANION","reason":"Stopped locally on Windows desktop","restoredNormally":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED_LOCALLY"))
                .andExpect(jsonPath("$.stoppedBy").value("LOCAL_COMPANION"))
                .andExpect(jsonPath("$.restoredNormally").value(true));

        // 9. Start a second session and test offline connection-loss recovery sync
        MvcResult secondStart = mockMvc.perform(post("/api/focus-sessions")
                        .with(httpBasic("user@focusmode.local", "user123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":%d,"policyId":%d,"durationMinutes":10,"consentAccepted":true}
                                """.formatted(deviceId, policyId)))
                .andExpect(status().isCreated())
                .andReturn();
        Long secondSessionId = extractLong(secondStart.getResponse().getContentAsString(), "id");

        mockMvc.perform(post("/api/companion/sync-recovery")
                        .header("X-Device-Token", deviceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sessionId":%d,"offlineAction":"STOPPED_LOCALLY","reason":"Stopped offline during network drop","restoredNormally":true}
                                """.formatted(secondSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED_LOCALLY"))
                .andExpect(jsonPath("$.restoredNormally").value(true))
                .andExpect(jsonPath("$.recoveredAt").isNotEmpty());

        // 10. Session history returns both sessions
        mockMvc.perform(get("/api/focus-sessions")
                        .with(httpBasic("user@focusmode.local", "user123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 11. Admin overview succeeds for ADMIN role
        mockMvc.perform(get("/api/admin/overview")
                        .with(httpBasic("admin@focusmode.local", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPairedDevices").value(1))
                .andExpect(jsonPath("$.totalSessions").value(2));
    }

    private static String extractString(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertThat(m.find()).as("Expected key %s in %s", key, json).isTrue();
        return m.group(1);
    }

    private static Long extractLong(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json);
        assertThat(m.find()).as("Expected numeric key %s in %s", key, json).isTrue();
        return Long.parseLong(m.group(1));
    }
}
