package com.focusmode.companion;

import com.focusmode.entity.ProtectedApps;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Windows 10/11 desktop window controller for voluntary focus sessions.
 * Uses non-destructive Win32 ShowWindowAsync (SW_MINIMIZE / SW_RESTORE) via PowerShell
 * so covered distraction apps are gently minimized without ever terminating processes
 * or touching browsers, the companion agent, or essential Windows OS tools.
 */
public class WindowsAppController {

    private final boolean windowsOs;
    private final Set<String> minimizedApps = ConcurrentHashMap.newKeySet();

    public WindowsAppController() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        this.windowsOs = os.contains("win");
    }

    public boolean isWindowsOs() {
        return windowsOs;
    }

    public Set<String> getMinimizedApps() {
        return Collections.unmodifiableSet(minimizedApps);
    }

    public boolean hasHiddenWindows() {
        return !minimizedApps.isEmpty();
    }

    /**
     * Minimizes open windows for the given covered distraction apps, skipping any protected app.
     */
    public List<String> minimizeCoveredApps(List<String> coveredApps, Consumer<String> logger) {
        List<String> safeTargets = new ArrayList<>();
        for (String app : coveredApps) {
            if (app == null || app.isBlank()) {
                continue;
            }
            String clean = app.trim().replace(".exe", "");
            if (ProtectedApps.isProtected(clean)) {
                logger.accept("[GUARDRAIL] Skipped protected app: " + clean);
                continue;
            }
            safeTargets.add(clean);
        }

        if (safeTargets.isEmpty()) {
            return List.of();
        }

        if (!windowsOs) {
            minimizedApps.addAll(safeTargets);
            logger.accept("[SIMULATION] Minimized covered apps: " + String.join(", ", safeTargets));
            return safeTargets;
        }

        List<String> affected = runWindowsWindowCommand(safeTargets, 6 /* SW_MINIMIZE */, logger);
        minimizedApps.addAll(affected);
        if (!affected.isEmpty()) {
            logger.accept("[WINDOWS] Minimized distraction windows: " + String.join(", ", affected));
        }
        return affected;
    }

    /**
     * Restores all windows that were minimized during the focus session back to normal operation.
     */
    public List<String> restoreAllNormalOperation(Consumer<String> logger) {
        if (minimizedApps.isEmpty()) {
            logger.accept("[RESTORE] Normal operation verified (no minimized windows pending).");
            return List.of();
        }

        List<String> toRestore = new ArrayList<>(minimizedApps);
        minimizedApps.clear();

        if (!windowsOs) {
            logger.accept("[SIMULATION] Restored normal operation for: " + String.join(", ", toRestore));
            return toRestore;
        }

        List<String> restored = runWindowsWindowCommand(toRestore, 9 /* SW_RESTORE */, logger);
        logger.accept("[WINDOWS] Normal operation restored for: "
                + (restored.isEmpty() ? String.join(", ", toRestore) : String.join(", ", restored)));
        return restored.isEmpty() ? toRestore : restored;
    }

    private List<String> runWindowsWindowCommand(List<String> processNames, int showCmd, Consumer<String> logger) {
        List<String> affected = new ArrayList<>();
        StringBuilder nameArray = new StringBuilder("@(");
        for (int i = 0; i < processNames.size(); i++) {
            String safe = processNames.get(i).replaceAll("[^a-zA-Z0-9._-]", "");
            if (i > 0) nameArray.append(",");
            nameArray.append("'").append(safe).append("'");
        }
        nameArray.append(")");

        String script =
                "Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; " +
                "public class FocusWin32 { [DllImport(\"user32.dll\")] public static extern bool ShowWindowAsync(IntPtr hWnd, int nCmdShow); }'; " +
                "$targets = " + nameArray + "; " +
                "foreach ($t in $targets) { " +
                "  $procs = Get-Process -Name $t -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 }; " +
                "  foreach ($p in $procs) { " +
                "    [FocusWin32]::ShowWindowAsync($p.MainWindowHandle, " + showCmd + ") | Out-Null; " +
                "    Write-Output $p.ProcessName; " +
                "  } " +
                "}";

        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", script
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !affected.contains(trimmed)) {
                        affected.add(trimmed);
                    }
                }
            }
            process.waitFor();
        } catch (Exception ex) {
            logger.accept("[WINDOWS WARN] PowerShell window action failed: " + ex.getMessage());
        }
        return affected;
    }
}
