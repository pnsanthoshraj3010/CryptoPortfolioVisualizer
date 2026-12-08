import { APP_CONFIG } from '../config.js';
import { apiClient } from '../services/apiClient.js';
import { escapeHtml, formatDateTime } from './format.js';

const NAV_ITEMS = [
  {
    id: 'dashboard',
    label: 'Dashboard',
    href: './index.html',
    icon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="7" height="9" rx="1"/><rect x="14" y="3" width="7" height="5" rx="1"/><rect x="14" y="12" width="7" height="9" rx="1"/><rect x="3" y="16" width="7" height="5" rx="1"/></svg>`
  },
  {
    id: 'market',
    label: 'Market',
    href: './market.html',
    icon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="22 7 13.5 15.5 8.5 10.5 2 17"/><polyline points="16 7 22 7 22 13"/></svg>`
  },
  {
    id: 'transactions',
    label: 'Transactions',
    href: './transactions.html',
    icon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M16 3l4 4-4 4"/><path d="M20 7H4"/><path d="M8 21l-4-4 4-4"/><path d="M4 17h16"/></svg>`
  },
  {
    id: 'analytics',
    label: 'Analytics & P/L',
    href: './analytics.html',
    icon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 3v18h18"/><path d="M18 17V9"/><path d="M13 17V5"/><path d="M8 17v-3"/></svg>`
  },
  {
    id: 'watchlist',
    label: 'Watchlist',
    href: './watchlist.html',
    icon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>`
  }
];

export async function initAppShell({
  activePage,
  title,
  subtitle,
  actionsHtml = '',
  requireAuth = true
}) {
  const isCollapsed = localStorage.getItem(APP_CONFIG.STORAGE_KEYS.SIDEBAR_COLLAPSED) === 'true';
  if (isCollapsed) {
    document.body.classList.add('sidebar-collapsed');
  }

  let user = null;
  try {
    user = await apiClient.getSessionUser();
  } catch {
    if (requireAuth) {
      window.location.href = './login.html';
      throw new Error('Authentication required');
    }
  }

  const displayName = user ? (user.displayName || user.username) : 'Guest';
  const initials = displayName
    .split(/\s+|_/)
    .filter(Boolean)
    .slice(0, 2)
    .map(p => p[0].toUpperCase())
    .join('');

  const sidebarEl = document.getElementById('app-sidebar');
  if (sidebarEl) {
    const footerAction = user
      ? `<button class="nav-item" id="logoutBtn" style="border:none;background:transparent;width:100%;cursor:pointer;text-align:left;" title="Sign Out">
           <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
           <span class="nav-label">Sign Out</span>
         </button>`
      : `<a href="./login.html" class="nav-item" title="Sign In">
           <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><polyline points="10 17 15 12 10 7"/><line x1="15" y1="12" x2="3" y2="12"/></svg>
           <span class="nav-label">Sign In</span>
         </a>`;

    sidebarEl.innerHTML = `
      <div class="sidebar-header">
        <a href="./index.html" class="brand">
          <div class="brand-mark">₹</div>
          <div class="brand-text">
            <span class="brand-name">${APP_CONFIG.APP_NAME}</span>
            <span class="brand-sub">INR Portfolio Tracker</span>
          </div>
        </a>
        <button class="sidebar-collapse-btn" id="sidebarCollapseBtn" title="Toggle sidebar" aria-label="Toggle sidebar">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="15 18 9 12 15 6"/>
          </svg>
        </button>
      </div>

      <nav class="sidebar-nav" aria-label="Primary Navigation">
        <div class="sidebar-section-label">Portfolio</div>
        ${NAV_ITEMS.map(item => `
          <a href="${item.href}" class="nav-item ${item.id === activePage ? 'active' : ''}" title="${item.label}">
            ${item.icon}
            <span class="nav-label">${item.label}</span>
          </a>
        `).join('')}

        ${!user ? `
          <div class="sidebar-section-label" style="margin-top: 12px;">Account</div>
          <a href="./login.html" class="nav-item" title="Sign In">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><polyline points="10 17 15 12 10 7"/><line x1="15" y1="12" x2="3" y2="12"/></svg>
            <span class="nav-label">Login</span>
          </a>
          <a href="./register.html" class="nav-item" title="Create Account">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="8.5" cy="7" r="4"/><line x1="20" y1="8" x2="20" y2="14"/><line x1="23" y1="11" x2="17" y2="11"/></svg>
            <span class="nav-label">Register</span>
          </a>
        ` : ''}
      </nav>

      <div class="sidebar-footer">
        <div class="sidebar-user">
          <div class="user-avatar">${escapeHtml(initials)}</div>
          <div class="sidebar-user-meta">
            <div class="sidebar-user-name">${escapeHtml(displayName)}</div>
            <div class="sidebar-user-role">${user ? `Base Currency: ${escapeHtml(user.defaultCurrency || 'INR')} (₹)` : 'Not signed in'}</div>
          </div>
        </div>
        ${footerAction}
      </div>
    `;
  }

  const topbarEl = document.getElementById('app-topbar');
  if (topbarEl) {
    topbarEl.innerHTML = `
      <div class="topbar-left">
        <button class="mobile-menu-btn" id="mobileMenuBtn" aria-label="Open menu">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <line x1="3" y1="6" x2="21" y2="6"/><line x1="3" y1="12" x2="21" y2="12"/><line x1="3" y1="18" x2="21" y2="18"/>
          </svg>
        </button>
        <div class="page-title-group">
          <h1 class="page-title">${escapeHtml(title)}</h1>
          <p class="page-subtitle">${escapeHtml(subtitle)}</p>
        </div>
      </div>
      <div class="topbar-actions">
        <span class="text-muted" id="lastUpdatedLabel" style="font-size:11px;white-space:nowrap;"></span>
        <span class="badge badge-neutral" id="priceFeedBadge" title="CoinGecko INR price status">CoinGecko • INR</span>
        ${actionsHtml}
      </div>
    `;
  }

  let backdrop = document.getElementById('sidebarBackdrop');
  if (!backdrop) {
    backdrop = document.createElement('div');
    backdrop.id = 'sidebarBackdrop';
    backdrop.className = 'sidebar-backdrop';
    document.body.appendChild(backdrop);
  }

  if (!document.getElementById('toastContainer')) {
    const tc = document.createElement('div');
    tc.id = 'toastContainer';
    tc.className = 'toast-container';
    document.body.appendChild(tc);
  }

  document.getElementById('sidebarCollapseBtn')?.addEventListener('click', () => {
    const collapsed = document.body.classList.toggle('sidebar-collapsed');
    localStorage.setItem(APP_CONFIG.STORAGE_KEYS.SIDEBAR_COLLAPSED, String(collapsed));
  });

  document.getElementById('mobileMenuBtn')?.addEventListener('click', () => {
    document.body.classList.toggle('sidebar-mobile-open');
  });

  backdrop.addEventListener('click', () => {
    document.body.classList.remove('sidebar-mobile-open');
  });

  document.getElementById('logoutBtn')?.addEventListener('click', async () => {
    try {
      await apiClient.logout();
    } finally {
      window.location.href = './login.html';
    }
  });

  return user;
}

export function showToast(message, type = 'info') {
  let container = document.getElementById('toastContainer');
  if (!container) {
    container = document.createElement('div');
    container.id = 'toastContainer';
    container.className = 'toast-container';
    document.body.appendChild(container);
  }
  const toast = document.createElement('div');
  toast.className = `toast toast-${type}`;
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(() => {
    toast.style.opacity = '0';
    toast.style.transform = 'translateY(6px)';
    toast.style.transition = 'all 200ms ease';
    setTimeout(() => toast.remove(), 220);
  }, 3200);
}

export function openModal(modalId) {
  document.getElementById(modalId)?.classList.add('open');
}

export function closeModal(modalId) {
  document.getElementById(modalId)?.classList.remove('open');
}

export function coinBadgeHtml(coin) {
  const color = coin.color || '#3b82f6';
  const sym = escapeHtml((coin.symbol || '?').slice(0, 4));
  return `<div class="coin-badge" style="background: linear-gradient(135deg, ${color}, #0f172a);">${sym}</div>`;
}

export function updatePriceFeedStatus(lastUpdatedIso, stale = false) {
  const label = document.getElementById('lastUpdatedLabel');
  if (label) {
    label.textContent = lastUpdatedIso
      ? `Updated ${formatDateTime(lastUpdatedIso)}`
      : 'No cached timestamp';
  }
  const badge = document.getElementById('priceFeedBadge');
  if (badge) {
    badge.className = `badge ${stale ? 'badge-warn' : 'badge-gain'}`;
    badge.textContent = stale ? 'Cached Fallback • INR' : 'Live CoinGecko • INR';
    badge.title = stale
      ? 'External CoinGecko API unavailable or rate-limited; showing cached INR prices'
      : 'Live CoinGecko INR feed (auto-refreshes every 60s)';
  }
}

export function startPeriodicRefresh(refreshFn, intervalMs = APP_CONFIG.AUTO_REFRESH_MS) {
  const timerId = setInterval(() => {
    if (!document.hidden) {
      refreshFn();
    }
  }, intervalMs);
  window.addEventListener('beforeunload', () => clearInterval(timerId), { once: true });
  return timerId;
}
