// ================================================================
//  APEX TRUST BANK — Enterprise Banking Queue Simulator
//  Frontend Script — Connects to Java Backend via REST APIs
// ================================================================

'use strict';

// ── Constants ────────────────────────────────────────────────────
const API = {
    login:    '/api/login',
    status:   '/api/status',
    add:      '/api/add',
    serve:    '/api/serve',
    complete: '/api/complete',
    remove:   '/api/remove',
    search:   '/api/search'
};

const SERVICE_NAMES = {
    DEPOSIT:         'Cash / Cheque Deposit',
    WITHDRAWAL:      'Cash Withdrawal',
    LOAN_INQUIRY:    'Loan Inquiry',
    ACCOUNT_OPENING: 'Account Opening',
    OTHER:           'General Enquiry'
};

// ── State ────────────────────────────────────────────────────────
const STATE = {
    auth: { token: null, username: null, role: null, displayName: null },
    currentTab: 'tab-overview',
    pollingInterval: null
};

// ── Init ─────────────────────────────────────────────────────────
document.addEventListener('DOMContentLoaded', () => {
    lucide.createIcons();
    startClock();
    initTheme();
    bindEvents();
});

// ── Theme ────────────────────────────────────────────────────────
function initTheme() {
    if (localStorage.getItem('apex-theme') === 'dark') {
        document.body.classList.add('dark-theme');
        const icon = document.getElementById('global-theme-icon');
        if (icon) icon.setAttribute('data-lucide', 'sun');
        lucide.createIcons();
    }
}

document.getElementById('global-theme-toggle')?.addEventListener('click', () => {
    document.body.classList.toggle('dark-theme');
    const isDark = document.body.classList.contains('dark-theme');
    localStorage.setItem('apex-theme', isDark ? 'dark' : 'light');
    const icon = document.getElementById('global-theme-icon');
    if (icon) icon.setAttribute('data-lucide', isDark ? 'sun' : 'moon');
    lucide.createIcons();
});

// ── Clock ────────────────────────────────────────────────────────
function startClock() {
    const el = document.getElementById('current-time');
    if (!el) return;
    const tick = () => el.textContent = new Date().toLocaleTimeString([], {
        hour: '2-digit', minute: '2-digit', second: '2-digit'
    });
    tick();
    setInterval(tick, 1000);
}

// ── Event Bindings ───────────────────────────────────────────────
function bindEvents() {
    // Login form
    document.getElementById('login-form')?.addEventListener('submit', handleLogin);

    // Password toggle
    document.getElementById('btn-toggle-pass')?.addEventListener('click', () => {
        const input = document.getElementById('password');
        const icon  = document.getElementById('eye-icon');
        const isHidden = input.type === 'password';
        input.type = isHidden ? 'text' : 'password';
        icon.setAttribute('data-lucide', isHidden ? 'eye-off' : 'eye');
        lucide.createIcons();
    });

    // Logout
    document.getElementById('btn-logout')?.addEventListener('click', handleLogout);

    // Nav tabs
    document.querySelectorAll('.nav-link').forEach(btn => {
        btn.addEventListener('click', () => switchTab(btn.getAttribute('data-tab')));
    });

    // Kiosk form
    document.getElementById('add-customer-form')?.addEventListener('submit', handleAddCustomer);

    // Priority group show/hide
    document.getElementById('cust-type')?.addEventListener('change', (e) => {
        const pg = document.getElementById('priority-group');
        if (pg) pg.style.display = e.target.value === 'VIP' ? 'block' : 'none';
    });

    // Search
    document.getElementById('btn-search-token')?.addEventListener('click', handleSearch);
    document.getElementById('search-token-input')?.addEventListener('keydown', e => {
        if (e.key === 'Enter') handleSearch();
    });
}

// ── Quick Login Fill ─────────────────────────────────────────────
window.quickFill = function(user, pass) {
    document.getElementById('username').value = user;
    document.getElementById('password').value = pass;
};

// ================================================================
//  AUTHENTICATION
// ================================================================
async function handleLogin(e) {
    e.preventDefault();
    const usernameEl = document.getElementById('username');
    const passwordEl = document.getElementById('password');
    const errorEl    = document.getElementById('login-error');
    const errorText  = document.getElementById('error-text');
    const lockoutEl  = document.getElementById('lockout-banner');
    const warnEl     = document.getElementById('attempt-warning');
    const warnText   = document.getElementById('attempt-text');
    const btn        = document.getElementById('btn-signin');

    hideEl(errorEl); hideEl(lockoutEl); hideEl(warnEl);
    btn.disabled = true;
    btn.innerHTML = '<i data-lucide="loader-2" style="animation:spin 1s linear infinite"></i> Signing in...';
    lucide.createIcons();

    try {
        const res  = await fetch(API.login, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ username: usernameEl.value.trim(), password: passwordEl.value })
        });
        const data = await res.json();

        if (data.success) {
            STATE.auth = { token: data.token, username: data.username, role: data.role, displayName: data.displayName };
            showDashboard();
        } else if (data.locked) {
            showEl(lockoutEl);
            const timer = document.getElementById('lockout-timer-text');
            if (timer) timer.textContent = data.message;
        } else {
            showEl(errorEl);
            if (errorText) errorText.textContent = data.message || 'Invalid credentials.';
            // Show warning if attempts remain
            const match = data.message?.match(/(\d+) attempt/);
            if (match) {
                showEl(warnEl);
                if (warnText) warnText.textContent = match[0] + 's remaining';
            }
        }
    } catch (err) {
        showEl(errorEl);
        if (errorText) errorText.textContent = 'Cannot connect to server. Please try again.';
    } finally {
        btn.disabled = false;
        btn.innerHTML = '<i data-lucide="log-in"></i> <span>Sign In Securely</span>';
        lucide.createIcons();
    }
}

function showDashboard() {
    hideEl(document.getElementById('login-screen'));
    showEl(document.getElementById('dashboard-container'));
    document.getElementById('dash-username').textContent = STATE.auth.displayName || STATE.auth.username;
    document.getElementById('dash-role').textContent     = STATE.auth.role || 'Staff';
    startPolling();
    fetchQueueStatus();
    switchTab('tab-overview');
    lucide.createIcons();
}

function handleLogout() {
    STATE.auth = { token: null, username: null, role: null, displayName: null };
    stopPolling();
    hideEl(document.getElementById('dashboard-container'));
    showEl(document.getElementById('login-screen'));
    document.getElementById('username').value = '';
    document.getElementById('password').value = '';
    hideEl(document.getElementById('login-error'));
    hideEl(document.getElementById('lockout-banner'));
    lucide.createIcons();
}

// ================================================================
//  TAB NAVIGATION
// ================================================================
function switchTab(tabId) {
    STATE.currentTab = tabId;

    document.querySelectorAll('.nav-link').forEach(btn => {
        btn.classList.toggle('active', btn.getAttribute('data-tab') === tabId);
    });
    document.querySelectorAll('.tab-panel').forEach(pane => {
        pane.classList.toggle('active-panel', pane.id === tabId);
    });

    const titles = {
        'tab-overview': ['Operations Dashboard',   'Real-time queue and counter management'],
        'tab-kiosk':    ['Customer Kiosk',         'Issue new tokens and register customers'],
        'tab-search':   ['Token Search',           'Look up customer status by token number'],
        'tab-queues':   ['Queue Management',       'View, manage and remove customers from the queue']
    };
    const [title, sub] = titles[tabId] || ['Dashboard', ''];
    document.getElementById('page-title').textContent    = title;
    document.getElementById('page-subtitle').textContent = sub;

    if (tabId === 'tab-overview' || tabId === 'tab-queues') fetchQueueStatus();
    lucide.createIcons();
}

// ================================================================
//  POLLING / DATA FETCHING
// ================================================================
function startPolling() {
    stopPolling();
    STATE.pollingInterval = setInterval(fetchQueueStatus, 4000);
}

function stopPolling() {
    if (STATE.pollingInterval) {
        clearInterval(STATE.pollingInterval);
        STATE.pollingInterval = null;
    }
}

async function fetchQueueStatus() {
    try {
        const res  = await fetch(API.status);
        const data = await res.json();
        renderDashboard(data);
    } catch (err) {
        console.warn('Status fetch failed:', err);
    }
}

// ================================================================
//  RENDER DASHBOARD
// ================================================================
function renderDashboard(data) {
    // ── Stat Cards ───────────────────────────────────────────────
    animateNumber('stat-total',  data.totalWaiting  || 0);
    animateNumber('stat-vip',    data.vipWaiting     || 0);
    animateNumber('stat-normal', data.normalWaiting  || 0);
    animateNumber('stat-served', data.history?.length || 0);

    // ── Tellers ──────────────────────────────────────────────────
    renderTellers(data.tellers || []);

    // ── Queue Lists ──────────────────────────────────────────────
    renderQueueList(data.vipList,    'vip-queue-list',    true);
    renderQueueList(data.normalList, 'normal-queue-list', false);

    const vipBadge    = document.getElementById('vip-count-badge');
    const normalBadge = document.getElementById('normal-count-badge');
    if (vipBadge)    vipBadge.textContent    = `${data.vipWaiting || 0} waiting`;
    if (normalBadge) normalBadge.textContent = `${data.normalWaiting || 0} waiting`;

    // ── Queue Management Directory ───────────────────────────────
    renderQueueDirectory(data.vipList || [], data.normalList || []);
    renderHistoryTable(data.history || []);

    // ── Queue Analytics & Performance updates ────────────────────
    const activeTellers = data.tellers ? data.tellers.filter(t => t.currentCustomer != null).length : 0;
    const totalTellers  = data.tellers ? data.tellers.length : 0;
    const occupancyPct  = totalTellers > 0 ? Math.round((activeTellers / totalTellers) * 100) : 0;

    const occVal = document.getElementById('an-occupancy-val');
    const occBar = document.getElementById('an-occupancy-bar');
    if (occVal) occVal.textContent = occupancyPct + '%';
    if (occBar) occBar.style.width = occupancyPct + '%';

    // Calculate Average Wait Time based on queue sizes
    const vipCount  = data.vipWaiting || 0;
    const normCount = data.normalWaiting || 0;
    const totalWait = (vipCount * 3) + (normCount * 5); // 3m per VIP, 5m per Normal
    const totalW    = data.totalWaiting || 0;
    const avgWait   = totalW > 0 ? Math.round(totalWait / totalW) : 0;

    const waitVal = document.getElementById('an-wait-val');
    const waitBar = document.getElementById('an-wait-bar');
    if (waitVal) waitVal.textContent = avgWait > 0 ? `~${avgWait} Mins` : '0 Mins';
    if (waitBar) {
        const waitProgress = Math.min(Math.round((avgWait / 25) * 100), 100);
        waitBar.style.width = waitProgress + '%';
    }

    // Calculate Load factor
    const loadVal = document.getElementById('an-load-val');
    const loadBar = document.getElementById('an-load-bar');
    let loadStr = 'Low';
    let loadPct = 15;
    let loadColor = 'var(--green)';

    if (totalW > 8) {
        loadStr = 'Critical';
        loadPct = 90;
        loadColor = 'var(--red)';
    } else if (totalW > 4) {
        loadStr = 'Moderate';
        loadPct = 55;
        loadColor = 'var(--gold)';
    }

    if (loadVal) loadVal.textContent = loadStr;
    if (loadBar) {
        loadBar.style.width = loadPct + '%';
        loadBar.style.background = loadColor;
    }

    lucide.createIcons();
}

function animateNumber(id, target) {
    const el = document.getElementById(id);
    if (!el) return;
    const current = parseInt(el.textContent) || 0;
    if (current === target) return;
    const step = target > current ? 1 : -1;
    let val = current;
    const timer = setInterval(() => {
        val += step;
        el.textContent = val;
        if (val === target) clearInterval(timer);
    }, 40);
}

// ── Teller Cards ─────────────────────────────────────────────────
function renderTellers(tellers) {
    const container = document.getElementById('tellers-container');
    if (!container) return;
    container.innerHTML = '';

    tellers.forEach(t => {
        const isIdle    = t.currentCustomer == null;
        const isVip     = !isIdle && t.currentCustomer.type === 'VIP';
        const chipCls   = t.specialty === 'VIP' ? 'chip-gold' : 'chip-blue';
        const chipLabel = t.specialty === 'VIP' ? 'VIP Desk' : 'Regular';
        const borderStyle = isIdle ? '' :
            (isVip ? 'border-top:3px solid var(--gold) !important;' : 'border-top:3px solid var(--blue) !important;');

        const customerHtml = isIdle
            ? `<div class="teller-idle">Station Idle</div>`
            : `<div class="teller-cust-name" title="${esc(t.currentCustomer.name)}">${esc(t.currentCustomer.name)}</div>
               <div class="teller-cust-token ${isVip ? 'vip' : ''}">${t.currentCustomer.token} &bull; ${SERVICE_NAMES[t.currentCustomer.serviceType] || t.currentCustomer.serviceType}</div>`;

        const card = document.createElement('div');
        card.className = 'teller-card';
        card.style.cssText = borderStyle;
        card.innerHTML = `
            <div class="teller-card-head">
                <div>
                    <div class="teller-card-name">${esc(t.name)}</div>
                    <div class="teller-card-sub">Served: ${t.servedCount} clients</div>
                </div>
                <span class="chip ${chipCls}">${chipLabel}</span>
            </div>
            <div class="teller-card-body">
                <div class="teller-status-lbl">${isIdle ? 'Status' : 'Now Serving'}</div>
                ${customerHtml}
            </div>
            <div class="teller-card-actions">
                <button class="btn btn-primary btn-sm" onclick="serveNext(${t.id})">
                    <i data-lucide="play"></i> Serve Next
                </button>
                <button class="btn btn-secondary btn-sm" onclick="completeTeller(${t.id})" ${isIdle ? 'disabled' : ''}>
                    <i data-lucide="check"></i> Done
                </button>
            </div>`;
        container.appendChild(card);
    });
}

// ── Queue Lists ──────────────────────────────────────────────────
function renderQueueList(list, elementId, isVip) {
    const el = document.getElementById(elementId);
    if (!el) return;
    el.innerHTML = '';

    if (!list || list.length === 0) {
        el.innerHTML = `<div class="empty-state">
            <i data-lucide="inbox"></i>
            <span>${isVip ? 'No VIP customers waiting' : 'No customers waiting'}</span>
        </div>`;
        return;
    }

    list.forEach((c, i) => {
        const badgeCls = isVip ? 'vip' : 'nor';
        const chip     = isVip
            ? `<span class="chip chip-gold">Priority ${c.priority}</span>`
            : `<span class="q-wait">#${i + 1}</span>`;

        const item = document.createElement('div');
        item.className = 'q-item';
        item.innerHTML = `
            <div class="q-item-l">
                <div class="q-token-badge ${badgeCls}">${c.token}</div>
                <div>
                    <div class="q-name">${esc(c.name)}</div>
                    <div class="q-service">${SERVICE_NAMES[c.serviceType] || c.serviceType}</div>
                </div>
            </div>
            <div class="q-item-r">${chip}</div>`;
        el.appendChild(item);
    });
}

// ── Queue Directory (Management Tab) ────────────────────────────
function renderQueueDirectory(vipList, normalList) {
    const body = document.getElementById('queue-directory-body');
    if (!body) return;
    body.innerHTML = '';

    const all = [...vipList, ...normalList];
    if (all.length === 0) {
        body.innerHTML = `<tr><td colspan="7" class="table-empty">No customers currently in queue</td></tr>`;
        return;
    }

    all.forEach(c => {
        const isVip   = c.type === 'VIP';
        const typeBadge = isVip
            ? `<span class="chip chip-gold">VIP</span>`
            : `<span class="chip chip-blue">Regular</span>`;
        const time = new Date(c.arrivalTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        const row  = document.createElement('tr');
        row.innerHTML = `
            <td><strong>${c.token}</strong></td>
            <td>${esc(c.name)}</td>
            <td>${typeBadge}</td>
            <td>${SERVICE_NAMES[c.serviceType] || c.serviceType}</td>
            <td>${isVip ? c.priority : '—'}</td>
            <td>${time}</td>
            <td>
                <button class="btn-remove" onclick="removeCustomer('${c.token}')">
                    <i data-lucide="trash-2"></i> Remove
                </button>
            </td>`;
        body.appendChild(row);
    });
}

// ── History Table ────────────────────────────────────────────────
function renderHistoryTable(history) {
    const body = document.getElementById('history-directory-body');
    if (!body) return;
    body.innerHTML = '';

    if (!history || history.length === 0) {
        body.innerHTML = `<tr><td colspan="6" class="table-empty">No transaction history for this session</td></tr>`;
        return;
    }

    history.forEach(c => {
        const isVip = c.type === 'VIP';
        const typeBadge = isVip
            ? `<span class="chip chip-gold">VIP</span>`
            : `<span class="chip chip-blue">Regular</span>`;
        const time = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        const row  = document.createElement('tr');
        row.innerHTML = `
            <td><strong>${c.token}</strong></td>
            <td>${esc(c.name)}</td>
            <td>${typeBadge}</td>
            <td>${SERVICE_NAMES[c.serviceType] || c.serviceType}</td>
            <td><span class="chip chip-green"><span class="status-dot" style="width:6px;height:6px;border-radius:50%;background:var(--green);display:inline-block;margin-right:4px;"></span>Completed</span></td>
            <td>${time}</td>`;
        body.appendChild(row);
    });
}

// ================================================================
//  TELLER ACTIONS
// ================================================================
window.serveNext = async function(tellerId) {
    try {
        const res  = await fetch(API.serve, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ tellerId: String(tellerId) })
        });
        const data = await res.json();
        if (data.success) {
            const msg = data.customer
                ? `Now serving: ${data.customer.name} (${data.customer.token})`
                : (data.message || 'Queue is empty.');
            showToast(msg, data.customer ? 'success' : 'info');
            fetchQueueStatus();
        } else {
            showToast(data.message || 'Failed to serve next.', 'error');
        }
    } catch (e) {
        showToast('Connection error.', 'error');
    }
};

window.completeTeller = async function(tellerId) {
    try {
        const res  = await fetch(API.complete, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ tellerId: String(tellerId) })
        });
        const data = await res.json();
        if (data.success) {
            showToast('Service completed. Counter cleared.', 'success');
            fetchQueueStatus();
        } else {
            showToast('No customer to complete.', 'info');
        }
    } catch (e) {
        showToast('Connection error.', 'error');
    }
};

// ================================================================
//  ADD CUSTOMER (KIOSK)
// ================================================================
async function handleAddCustomer(e) {
    e.preventDefault();
    const name     = document.getElementById('cust-name').value.trim();
    const type     = document.getElementById('cust-type').value;
    const service  = document.getElementById('cust-service').value;
    const priority = document.getElementById('cust-priority')?.value || '1';

    if (!name) { showToast('Please enter customer name.', 'error'); return; }

    const btn = e.target.querySelector('button[type="submit"]');
    btn.disabled = true;

    try {
        const res  = await fetch(API.add, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ name, type, serviceType: service, priority })
        });
        const data = await res.json();

        if (data.success) {
            showToast(`Token generated: ${data.customer.token} for ${data.customer.name}`, 'success');
            renderReceipt(data.customer);
            e.target.reset();
            document.getElementById('priority-group').style.display = 'none';
            fetchQueueStatus();
        } else {
            showToast(data.message || 'Failed to add customer.', 'error');
        }
    } catch (err) {
        showToast('Server connection failed.', 'error');
    } finally {
        btn.disabled = false;
    }
}

function renderReceipt(customer) {
    const placeholder = document.querySelector('.receipt-placeholder');
    const content     = document.getElementById('receipt-content');
    if (placeholder) hideEl(placeholder);
    if (!content) return;
    showEl(content);

    document.getElementById('receipt-token').textContent          = customer.token;
    document.getElementById('receipt-name').textContent           = customer.name;
    document.getElementById('receipt-service-display').textContent = SERVICE_NAMES[customer.serviceType] || customer.serviceType;
    document.getElementById('receipt-time-display').textContent   = new Date(customer.arrivalTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });

    const typeEl = document.getElementById('receipt-type');
    if (typeEl) {
        typeEl.className = `rs-type chip ${customer.type === 'VIP' ? 'chip-gold' : 'chip-blue'}`;
        typeEl.textContent = customer.type === 'VIP' ? `VIP — Priority ${customer.priority}` : 'Regular Customer';
    }
}

// ================================================================
//  SEARCH
// ================================================================
async function handleSearch() {
    const input     = document.getElementById('search-token-input');
    const resultBox = document.getElementById('search-result-container');
    const token     = input?.value.trim();

    if (!token) { showToast('Enter a token number to search.', 'error'); return; }
    if (!resultBox) return;

    resultBox.innerHTML = '<div style="text-align:center;padding:20px;color:var(--tx-3)">Searching...</div>';
    showEl(resultBox);

    try {
        const res  = await fetch(`${API.search}?token=${encodeURIComponent(token)}`);
        const data = await res.json();

        if (data.found) {
            const c          = data.customer;
            const isVip      = c.type === 'VIP';
            const posLabel   = data.position <= 0 ? 'Currently Serving' : `Position #${data.position}`;
            const waitLabel  = data.estimatedWaitTime === 0 ? 'Instant' : `~${data.estimatedWaitTime} minutes`;
            const statusCls  = data.position <= 0 ? 'chip-green' : 'chip-gold';

            resultBox.innerHTML = `
                <div class="sr-header">
                    <div class="sr-name">Token: ${c.token}</div>
                    <span class="chip ${statusCls}">${data.status}</span>
                </div>
                <div class="sr-grid">
                    <div class="sr-item"><label>Customer Name</label><span>${esc(c.name)}</span></div>
                    <div class="sr-item"><label>Customer Type</label><span>${isVip ? 'VIP Priority' : 'Regular'}</span></div>
                    <div class="sr-item"><label>Service Requested</label><span>${SERVICE_NAMES[c.serviceType] || c.serviceType}</span></div>
                    <div class="sr-item"><label>Queue Position</label><span style="color:var(--blue);font-weight:800">${posLabel}</span></div>
                    <div class="sr-item"><label>Estimated Wait</label><span style="color:var(--teal);font-weight:700">${waitLabel}</span></div>
                    <div class="sr-item"><label>Arrival Time</label><span>${new Date(c.arrivalTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span></div>
                </div>`;
        } else {
            resultBox.innerHTML = `
                <div style="text-align:center;padding:20px;color:var(--red);font-weight:600">
                    <i data-lucide="alert-circle" style="display:block;margin:0 auto 8px;width:28px;height:28px;opacity:.7"></i>
                    Token "${esc(token)}" not found in any queue or history.
                </div>`;
            lucide.createIcons();
        }
    } catch (err) {
        resultBox.innerHTML = `<div style="text-align:center;padding:20px;color:var(--red)">Connection error. Try again.</div>`;
    }
}

// ================================================================
//  REMOVE CUSTOMER
// ================================================================
window.removeCustomer = async function(token) {
    if (!confirm(`Remove customer with token ${token} from queue?`)) return;

    try {
        const res  = await fetch(API.remove, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ token })
        });
        const data = await res.json();
        if (data.success) {
            showToast(`Customer ${token} removed from queue.`, 'success');
            fetchQueueStatus();
        } else {
            showToast(data.message || 'Could not remove customer.', 'error');
        }
    } catch (e) {
        showToast('Connection error.', 'error');
    }
};

// ================================================================
//  TOAST
// ================================================================
let _toastTimer = null;
function showToast(message, type = 'info') {
    const toast = document.getElementById('toast');
    const msgEl = document.getElementById('toast-message');
    const icon  = toast?.querySelector('.toast-icon');
    if (!toast || !msgEl) return;

    if (msgEl) msgEl.textContent = message;
    toast.className = `toast toast-${type}`;
    if (icon) icon.setAttribute('data-lucide', type === 'success' ? 'check-circle' : type === 'error' ? 'x-circle' : 'info');
    lucide.createIcons();
    showEl(toast);

    if (_toastTimer) clearTimeout(_toastTimer);
    _toastTimer = setTimeout(() => hideEl(toast), 4000);
}

// ================================================================
//  UTILITIES
// ================================================================
function showEl(el) { if (el) el.classList.remove('hidden'); }
function hideEl(el) { if (el) el.classList.add('hidden'); }
function esc(str)   { if (!str) return ''; return String(str).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); }
