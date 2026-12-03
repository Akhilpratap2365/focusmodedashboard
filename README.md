# FocusMode Dashboard & Windows Desktop Companion

Start and stop voluntary, timed focus sessions from a Spring Boot browser dashboard paired with a visible Java desktop companion for **Windows 10/11** (with automatic safe simulation mode on macOS/Linux).

## Key Capabilities

- **Explicit Pairing**: Generate a short-lived 6-digit pairing code in the browser dashboard and confirm it in the visible desktop companion window (`POST /api/devices/pair` & `POST /api/devices/pair/confirm`).
- **Pre-Session Transparency & Guardrails**: Displays covered distraction apps, fixed consented actions, and always-accessible protected apps (browsers, companion agent, Windows Explorer, Task Manager, Windows Settings) before starting. Server-side validation blocks adding protected apps to any policy.
- **Fixed Voluntary Actions**: Only reversible, non-destructive actions (`MINIMIZE_DISTRACTIONS`, `SHOW_REMINDER_BANNER`, `RESTORE_ON_END`) are permitted—no processes are ever terminated.
- **Synchronized Countdown, Local Stop & Expiry**: Live countdown in both browser and companion; prominent local Stop button in the desktop companion immediately restores minimized windows; automatic server & local expiry restores normal operation when time runs out.
- **Connection-Loss Recovery**: Companion persists active session state and pending offline stops in `~/.focusmode/companion.properties`, continues countdown and local stop while offline, and reconciles via `/api/companion/sync-recovery` on reconnect.
- **Roles (`USER`, `ADMIN`) & Session History**: Full session history and restoration audit table for users, plus an Admin Console for creating/managing focus policies and monitoring paired devices.

## Data Model

- `User` (`users`)
- `DevicePairing` (`device_pairings`)
- `FocusPolicy` (`focus_policies`)
- `FocusSession` (`focus_sessions`)

## API & Event Routes

| Method | Route | Role / Auth | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Public | Create a `USER` account |
| `POST` | `/api/auth/login` | Public | Sign in (session cookie or HTTP Basic) |
| `GET` | `/api/auth/me` | Authenticated | Current signed-in user |
| `POST` | `/api/devices/pair` | User / Admin | Generate 6-digit explicit pairing code |
| `POST` | `/api/devices/pair/confirm` | Companion | Confirm 6-digit code & receive `X-Device-Token` |
| `GET` | `/api/devices` | User / Admin | List paired devices & live online status |
| `DELETE` | `/api/devices/{id}` | User / Admin | Revoke a paired device |
| `GET` | `/api/policies` | User / Admin | List focus policies with covered & protected apps |
| `POST` / `PUT` / `DELETE` | `/api/policies` | **Admin** | Manage focus policies (enforces protected-app allowlist) |
| `POST` | `/api/focus-sessions` | User / Admin | Start a voluntary timed focus session |
| `POST` | `/api/focus-sessions/{id}/stop` | User or Companion (`X-Device-Token`) | Stop session from dashboard or locally from companion |
| `GET` | `/api/focus-sessions` | User / Admin | Retrieve session history & restoration status |
| `GET` | `/api/focus-sessions/stream` | User / Admin | Server-Sent Events (SSE) live dashboard stream |
| `POST` | `/api/companion/heartbeat` | Companion (`X-Device-Token`) | Liveness heartbeat & active session sync |
| `POST` | `/api/companion/sync-recovery` | Companion (`X-Device-Token`) | Reconcile offline local stop or offline expiry |
| `GET` | `/api/admin/overview` | **Admin** | System-wide users, devices, and session metrics |

## Running Locally

### 1. Start the Spring Boot Dashboard
Ensure MySQL is running (configured in `src/main/resources/application.properties`), then run:
```bash
./mvnw spring-boot:run
```
(On Windows: `mvnw.cmd spring-boot:run`, or run `FocusModeDashboardApplication` in IntelliJ IDEA.)

Open **http://localhost:8080** in your browser.

Seeded demo accounts:
- **User**: `user@focusmode.local` / `user123`
- **Admin**: `admin@focusmode.local` / `admin123`

### 2. Launch the Visible Windows Desktop Companion
Run `run-companion.bat` (Windows) or `FocusCompanionApp.main()` in IntelliJ IDEA.

## Demo Checklist Walkthrough

1. **Sign In**: Open `http://localhost:8080` and sign in as Demo User (`user@focusmode.local` / `user123`).
2. **Pair the Agent**: Click **Generate Pairing Code** in the browser, enter the 6-digit code in the visible **FocusMode Desktop Companion** window, and click **Pair With Dashboard**. Confirm the device turns **ONLINE**.
3. **Begin a Timed Session**: Select the paired device, pick a policy (e.g., *Deep Work*), review the **Covered Distraction Apps** and **Always Accessible (Protected)** lists, check the explicit consent box, and click **Start Focus Session**. Notice covered apps (e.g., Discord/Spotify) are minimized while your browser, companion, and Windows tools remain accessible.
4. **Stop Locally & Verify Restoration**: Click **Stop Focus Session Locally & Restore Normal Operation** in the desktop companion window. Minimized windows restore immediately, the companion log confirms restoration, and the browser dashboard updates in real time showing `STOPPED_LOCALLY` and **Restored Normally** in Session History.
