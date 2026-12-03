(() => {
  const state = {
    user: null,
    devices: [],
    policies: [],
    activeSession: null,
    history: [],
    eventSource: null,
    countdownTimer: null
  };

  // ---- DOM Helpers ----
  const $ = (id) => document.getElementById(id);

  function showToast(message, isError = false) {
    const el = $('toast');
    el.textContent = message;
    el.classList.toggle('error', isError);
    el.classList.remove('hidden');
    clearTimeout(el._t);
    el._t = setTimeout(() => el.classList.add('hidden'), 4200);
  }

  async function api(path, options = {}) {
    const res = await fetch(path, {
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
      ...options
    });
    const text = await res.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch (_) {}
    if (!res.ok) {
      throw new Error(data.error || `Request failed (${res.status})`);
    }
    return data;
  }

  function formatTime(iso) {
    if (!iso) return '—';
    return new Date(iso).toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', second: '2-digit' });
  }

  function formatMMSS(totalSeconds) {
    const s = Math.max(0, Math.floor(totalSeconds));
    const mins = Math.floor(s / 60);
    const secs = s % 60;
    return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  }

  function esc(str) {
    return String(str ?? '').replace(/[&<>"']/g, (c) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
  }

  // ---- Auth ----
  async function checkAuth() {
    try {
      state.user = await api('/api/auth/me');
      enterApp();
    } catch (_) {
      showAuth();
    }
  }

  function showAuth() {
    closeEventStream();
    $('authView').classList.remove('hidden');
    $('dashboardView').classList.add('hidden');
    $('adminView').classList.add('hidden');
    $('userBar').classList.add('hidden');
  }

  async function enterApp() {
    $('authView').classList.add('hidden');
    $('userBar').classList.remove('hidden');
    $('userEmailLabel').textContent = state.user.email;
    $('userRoleBadge').textContent = state.user.role;

    const isAdmin = state.user.role === 'ADMIN';
    $('tabAdmin').classList.toggle('hidden', !isAdmin);
    switchTab('dashboard');

    await Promise.all([loadPolicies(), loadDevices(), loadActiveSession(), loadHistory()]);
    connectEventStream();
    startCountdownTicker();
  }

  function switchTab(tab) {
    $('tabDashboard').classList.toggle('active', tab === 'dashboard');
    $('tabAdmin').classList.toggle('active', tab === 'admin');
    $('dashboardView').classList.toggle('hidden', tab !== 'dashboard');
    $('adminView').classList.toggle('hidden', tab !== 'admin');
    if (tab === 'admin') {
      loadAdminOverview();
    }
  }

  // ---- SSE Real-Time Sync ----
  function connectEventStream() {
    closeEventStream();
    const es = new EventSource('/api/focus-sessions/stream');
    state.eventSource = es;

    const refreshAll = async () => {
      await Promise.all([loadDevices(), loadActiveSession(), loadHistory()]);
    };

    es.addEventListener('device_paired', (e) => {
      showToast('Desktop companion paired successfully!');
      $('pairingCodeBox').classList.add('hidden');
      loadDevices();
    });

    es.addEventListener('device_heartbeat', () => {
      loadDevices();
    });

    es.addEventListener('session_started', () => refreshAll());
    es.addEventListener('session_stopped', (e) => {
      const s = JSON.parse(e.data);
      showToast(`Session #${s.id} stopped (${s.stoppedBy}). Normal operation restored!`);
      refreshAll();
    });
    es.addEventListener('session_expired', (e) => {
      const s = JSON.parse(e.data);
      showToast(`Session #${s.id} expired cleanly. Normal operation restored!`);
      refreshAll();
    });
    es.addEventListener('connection_lost', () => {
      showConnectionAlert('Desktop companion heartbeat lost. Companion will continue countdown locally and restore apps on local stop or expiry.');
      refreshAll();
    });
    es.addEventListener('session_recovered', () => {
      hideConnectionAlert();
      showToast('Companion reconnected and recovered session state.');
      refreshAll();
    });
  }

  function closeEventStream() {
    if (state.eventSource) {
      state.eventSource.close();
      state.eventSource = null;
    }
  }

  function showConnectionAlert(msg) {
    const el = $('connectionAlert');
    el.textContent = msg;
    el.classList.remove('hidden');
  }

  function hideConnectionAlert() {
    $('connectionAlert').classList.add('hidden');
  }

  // ---- Policies & Pre-Session Transparency ----
  async function loadPolicies() {
    state.policies = await api('/api/policies');
    const sel = $('policySelect');
    sel.innerHTML = '';
    state.policies.forEach((p) => {
      const opt = document.createElement('option');
      opt.value = p.id;
      opt.textContent = `${p.name} (max ${p.maxDurationMinutes}m)`;
      sel.appendChild(opt);
    });
    renderSelectedPolicyPreview();
  }

  function renderSelectedPolicyPreview() {
    const policyId = Number($('policySelect').value);
    const policy = state.policies.find((p) => p.id === policyId) || state.policies[0];
    if (!policy) return;

    $('coveredAppsChips').innerHTML = policy.coveredApps
      .map((a) => `<span class="chip chip-covered">${esc(a)}</span>`)
      .join('');

    $('protectedAppsChips').innerHTML = policy.protectedApps
      .map((a) => `<span class="chip chip-protected">${esc(a)}</span>`)
      .join('');

    $('consentedActionsList').innerHTML = policy.consentedActions
      .map((act) => `<li><strong>${esc(act.label)}:</strong> ${esc(act.description)}</li>`)
      .join('');
  }

  // ---- Devices & Explicit Pairing ----
  async function loadDevices() {
    state.devices = await api('/api/devices');
    const pairedDevices = state.devices.filter((d) => d.status === 'PAIRED');

    const sel = $('deviceSelect');
    const prevVal = sel.value;
    sel.innerHTML = '';
    if (pairedDevices.length === 0) {
      sel.innerHTML = '<option value="">Pair a desktop companion first</option>';
    } else {
      pairedDevices.forEach((d) => {
        const opt = document.createElement('option');
        opt.value = d.id;
        opt.textContent = `${d.deviceName} (${d.osName}) — ${d.online ? 'Online' : 'Offline'}`;
        sel.appendChild(opt);
      });
      if (pairedDevices.some((d) => String(d.id) === prevVal)) {
        sel.value = prevVal;
      }
    }

    const listEl = $('devicesList');
    if (state.devices.length === 0) {
      listEl.innerHTML = '<p class="muted">No devices paired yet. Click "Generate Pairing Code" above.</p>';
      return;
    }

    listEl.innerHTML = state.devices.map((d) => {
      let badgeClass = 'badge-pending';
      let badgeText = d.status;
      if (d.status === 'PAIRED') {
        badgeClass = d.online ? 'badge-online' : 'badge-offline';
        badgeText = d.online ? 'ONLINE' : 'OFFLINE';
      } else if (d.status === 'REVOKED') {
        badgeClass = 'badge-revoked';
      }

      const codeInfo = d.status === 'PENDING' && d.pairingCode
        ? `<span class="tiny">Code: <strong>${esc(d.pairingCode)}</strong></span>`
        : `<span class="tiny muted">Last heartbeat: ${formatTime(d.lastHeartbeatAt)}</span>`;

      const revokeBtn = d.status !== 'REVOKED'
        ? `<button class="btn btn-ghost btn-sm" data-revoke-id="${d.id}">Revoke</button>`
        : '';

      return `
        <div class="device-item">
          <div class="device-meta">
            <strong>${esc(d.deviceName)}</strong>
            <span class="tiny muted">${esc(d.osName)} · v${esc(d.agentVersion)}</span>
            ${codeInfo}
          </div>
          <div style="display:flex;align-items:center;gap:8px;">
            <span class="badge ${badgeClass}">${badgeText}</span>
            ${revokeBtn}
          </div>
        </div>
      `;
    }).join('');

    listEl.querySelectorAll('[data-revoke-id]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        try {
          await api(`/api/devices/${btn.dataset.revokeId}`, { method: 'DELETE' });
          showToast('Device pairing revoked');
          loadDevices();
        } catch (err) {
          showToast(err.message, true);
        }
      });
    });
  }

  // ---- Focus Sessions ----
  async function loadActiveSession() {
    const res = await api('/api/focus-sessions/active');
    state.activeSession = res && res.id ? res : null;
    renderActiveSession();
  }

  function renderActiveSession() {
    const s = state.activeSession;
    const badge = $('sessionStatusBadge');

    if (!s) {
      badge.textContent = 'READY';
      badge.className = 'badge badge-idle';
      const mins = Number($('durationSelect').value || 25);
      $('timerClock').textContent = formatMMSS(mins * 60);
      $('timerSubtitle').textContent = 'Review covered apps below and start when ready.';
      $('startSessionBtn').classList.remove('hidden');
      $('stopSessionBtn').classList.add('hidden');
      $('sessionConfigForm').classList.remove('hidden');
      $('consentRow').classList.remove('hidden');
      hideConnectionAlert();
      return;
    }

    badge.textContent = 'ACTIVE';
    badge.className = 'badge badge-active';
    $('timerSubtitle').textContent =
      `Policy: ${s.policyName} · Device: ${s.deviceName} · You can stop here or locally on your desktop.`;
    $('startSessionBtn').classList.add('hidden');
    $('stopSessionBtn').classList.remove('hidden');
    $('sessionConfigForm').classList.add('hidden');
    $('consentRow').classList.add('hidden');

    if (s.connectionLostAt && !s.recoveredAt) {
      showConnectionAlert('Connection lost with paired companion. Local stop & auto-expiry remain active on your desktop.');
    } else {
      hideConnectionAlert();
    }

    // Show the active session's snapshot of covered apps
    $('coveredAppsChips').innerHTML = (s.coveredApps || [])
      .map((a) => `<span class="chip chip-covered">${esc(a)}</span>`)
      .join('');
    updateCountdownDisplay();
  }

  function startCountdownTicker() {
    clearInterval(state.countdownTimer);
    state.countdownTimer = setInterval(updateCountdownDisplay, 1000);
  }

  function updateCountdownDisplay() {
    const s = state.activeSession;
    if (!s || !s.expiresAt) return;
    const remSec = Math.max(0, Math.floor((new Date(s.expiresAt).getTime() - Date.now()) / 1000));
    $('timerClock').textContent = formatMMSS(remSec);
    if (remSec === 0) {
      setTimeout(() => {
        loadActiveSession();
        loadHistory();
      }, 1500);
    }
  }

  async function loadHistory() {
    state.history = await api('/api/focus-sessions');
    $('statTotal').textContent = `${state.history.length} Sessions`;
    const restoredCount = state.history.filter((s) => s.restoredNormally).length;
    $('statRestored').textContent = `${restoredCount} Restored`;

    const body = $('historyBody');
    if (state.history.length === 0) {
      body.innerHTML = '<tr><td colspan="9" class="muted center">No focus sessions recorded yet.</td></tr>';
      return;
    }

    body.innerHTML = state.history.map((s) => {
      const statusBadge = s.status === 'ACTIVE' ? 'badge-active'
        : s.status === 'STOPPED_LOCALLY' ? 'badge-stopped'
        : s.status === 'EXPIRED' || s.status === 'RECOVERED' ? 'badge-online'
        : 'badge-idle';

      const restoredLabel = s.status === 'ACTIVE'
        ? '<span class="muted">In Progress</span>'
        : (s.restoredNormally ? '<span style="color:#4ade80;font-weight:600;">Restored Normally</span>' : '<span class="muted">Pending</span>');

      return `
        <tr>
          <td>#${s.id}</td>
          <td><strong>${esc(s.policyName)}</strong></td>
          <td>${esc(s.deviceName)}</td>
          <td>${s.durationMinutes} min</td>
          <td><span class="badge ${statusBadge}">${esc(s.status)}</span></td>
          <td>${esc(s.stoppedBy || '—')}</td>
          <td>${restoredLabel}</td>
          <td>${formatTime(s.startedAt)}</td>
          <td>${formatTime(s.endedAt)}</td>
        </tr>
      `;
    }).join('');
  }

  // ---- Admin Console ----
  async function loadAdminOverview() {
    try {
      const [overview, policies] = await Promise.all([
        api('/api/admin/overview'),
        api('/api/policies?includeInactive=true')
      ]);

      $('admUsers').textContent = overview.totalUsers;
      $('admPaired').textContent = overview.totalPairedDevices;
      $('admOnline').textContent = overview.onlineDevices;
      $('admActive').textContent = overview.activeSessions;
      $('admSessions').textContent = overview.totalSessions;

      $('adminPoliciesList').innerHTML = policies.map((p) => `
        <div class="device-item">
          <div class="device-meta">
            <strong>${esc(p.name)} ${p.active ? '' : '(Inactive)'}</strong>
            <span class="tiny muted">Covered: ${esc(p.coveredApps.join(', '))}</span>
            <span class="tiny muted">Default ${p.defaultDurationMinutes}m · Max ${p.maxDurationMinutes}m · Reminder ${p.reminderIntervalMinutes}m</span>
          </div>
          ${p.active ? `<button class="btn btn-ghost btn-sm" data-deactivate-pol="${p.id}">Deactivate</button>` : ''}
        </div>
      `).join('');

      $('adminPoliciesList').querySelectorAll('[data-deactivate-pol]').forEach((btn) => {
        btn.addEventListener('click', async () => {
          try {
            await api(`/api/policies/${btn.dataset.deactivatePol}`, { method: 'DELETE' });
            showToast('Policy deactivated');
            loadAdminOverview();
            loadPolicies();
          } catch (err) {
            showToast(err.message, true);
          }
        });
      });

      $('adminDevicesBody').innerHTML = overview.devices.map((d) => `
        <tr>
          <td>#${d.id}</td>
          <td>${esc(d.ownerEmail)}</td>
          <td>${esc(d.deviceName)}</td>
          <td>${esc(d.osName)}</td>
          <td><span class="badge ${d.status === 'PAIRED' ? 'badge-online' : 'badge-idle'}">${esc(d.status)}</span></td>
          <td>${d.online ? '<span style="color:#4ade80;">Online</span>' : '<span class="muted">Offline</span>'}</td>
          <td>${formatTime(d.lastHeartbeatAt)}</td>
        </tr>
      `).join('') || '<tr><td colspan="7" class="muted center">No devices registered yet.</td></tr>';
    } catch (err) {
      showToast(err.message, true);
    }
  }

  // ---- Event Listeners ----
  $('showLoginTab').addEventListener('click', () => {
    $('showLoginTab').classList.add('active');
    $('showRegisterTab').classList.remove('active');
    $('loginForm').classList.remove('hidden');
    $('registerForm').classList.add('hidden');
  });

  $('showRegisterTab').addEventListener('click', () => {
    $('showRegisterTab').classList.add('active');
    $('showLoginTab').classList.remove('active');
    $('registerForm').classList.remove('hidden');
    $('loginForm').classList.add('hidden');
  });

  $('fillUserBtn').addEventListener('click', () => {
    $('loginEmail').value = 'user@focusmode.local';
    $('loginPassword').value = 'user123';
  });

  $('fillAdminBtn').addEventListener('click', () => {
    $('loginEmail').value = 'admin@focusmode.local';
    $('loginPassword').value = 'admin123';
  });

  $('loginForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      state.user = await api('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({
          email: $('loginEmail').value,
          password: $('loginPassword').value
        })
      });
      showToast(`Signed in as ${state.user.email}`);
      enterApp();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  $('registerForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      state.user = await api('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify({
          name: $('regName').value,
          email: $('regEmail').value,
          password: $('regPassword').value
        })
      });
      showToast('Account created!');
      enterApp();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  $('logoutBtn').addEventListener('click', async () => {
    await api('/api/auth/logout', { method: 'POST' });
    state.user = null;
    showAuth();
  });

  $('tabDashboard').addEventListener('click', () => switchTab('dashboard'));
  $('tabAdmin').addEventListener('click', () => switchTab('admin'));

  $('policySelect').addEventListener('change', renderSelectedPolicyPreview);
  $('durationSelect').addEventListener('change', () => {
    if (!state.activeSession) {
      $('timerClock').textContent = formatMMSS(Number($('durationSelect').value) * 60);
    }
  });

  $('generateCodeBtn').addEventListener('click', async () => {
    try {
      const pairing = await api('/api/devices/pair', {
        method: 'POST',
        body: JSON.stringify({
          deviceName: $('newDeviceName').value || 'Windows Desktop Companion',
          osName: 'Windows 11'
        })
      });
      $('pairingCodeValue').textContent = pairing.pairingCode;
      $('pairingCodeBox').classList.remove('hidden');
      showToast(`Pairing code ${pairing.pairingCode} generated! Enter it in the desktop companion.`);
      loadDevices();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  $('startSessionBtn').addEventListener('click', async () => {
    const deviceId = Number($('deviceSelect').value);
    const policyId = Number($('policySelect').value);
    const durationMinutes = Number($('durationSelect').value);
    const consentAccepted = $('consentCheckbox').checked;

    if (!deviceId) {
      showToast('Please pair a desktop companion device first.', true);
      return;
    }
    if (!consentAccepted) {
      showToast('Please confirm voluntary consent before starting a focus session.', true);
      return;
    }

    try {
      state.activeSession = await api('/api/focus-sessions', {
        method: 'POST',
        body: JSON.stringify({ deviceId, policyId, durationMinutes, consentAccepted })
      });
      $('consentCheckbox').checked = false;
      showToast('Voluntary focus session started!');
      renderActiveSession();
      loadHistory();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  $('stopSessionBtn').addEventListener('click', async () => {
    if (!state.activeSession) return;
    try {
      await api(`/api/focus-sessions/${state.activeSession.id}/stop`, {
        method: 'POST',
        body: JSON.stringify({
          stoppedBy: 'BROWSER_DASHBOARD',
          reason: 'Stopped voluntarily from browser dashboard',
          restoredNormally: true
        })
      });
      state.activeSession = null;
      showToast('Focus session stopped. Desktop companion will restore normal operation.');
      renderActiveSession();
      loadHistory();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  $('policyForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const coveredApps = $('polApps').value.split(',').map((s) => s.trim()).filter(Boolean);
    const consentedActions = Array.from(document.querySelectorAll('input[name="polAction"]:checked'))
      .map((cb) => cb.value);

    try {
      await api('/api/policies', {
        method: 'POST',
        body: JSON.stringify({
          name: $('polName').value,
          description: $('polDesc').value,
          coveredApps,
          consentedActions,
          defaultDurationMinutes: Number($('polDefaultMin').value),
          maxDurationMinutes: Number($('polMaxMin').value),
          reminderIntervalMinutes: Number($('polRemMin').value),
          active: true
        })
      });
      $('policyForm').reset();
      showToast('Focus policy created!');
      loadPolicies();
      loadAdminOverview();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  checkAuth();
})();
