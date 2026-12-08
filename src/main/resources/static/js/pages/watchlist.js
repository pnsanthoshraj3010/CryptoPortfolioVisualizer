import { apiClient } from '../services/apiClient.js';
import {
  formatInr,
  formatPct,
  pnlBadgeClass,
  escapeHtml
} from '../utils/format.js';
import {
  initAppShell,
  showToast,
  openModal,
  closeModal,
  coinBadgeHtml,
  updatePriceFeedStatus,
  startPeriodicRefresh
} from '../utils/ui.js';
import { buildSparklineSvg } from '../utils/charts.js';

let watchlist = [];
let allCoins = [];

async function loadWatchlist() {
  const tbody = document.getElementById('watchlistTableBody');
  try {
    const [wl, coins] = await Promise.all([
      apiClient.getWatchlist(),
      apiClient.getMarketCoins()
    ]);
    watchlist = wl;
    allCoins = coins;
    const anyStale = coins.some(c => c.stale);
    const latestTs = coins.map(c => c.lastUpdated).filter(Boolean).sort().pop() || new Date().toISOString();
    updatePriceFeedStatus(latestTs, anyStale);
    populateAddDropdown();
    renderTable();
  } catch (err) {
    if (tbody) {
      tbody.innerHTML = `
        <tr>
          <td colspan="7">
            <div class="empty-state">
              <div class="empty-state-title">Unable to load watchlist</div>
              <p>${escapeHtml(err.message || 'Please check your connection and try again.')}</p>
              <button class="btn btn-secondary btn-sm" id="retryWatchlistBtn">Retry</button>
            </div>
          </td>
        </tr>
      `;
      document.getElementById('retryWatchlistBtn')?.addEventListener('click', loadWatchlist);
    }
    showToast(err.message || 'Failed to load watchlist', 'error');
  }
}

function populateAddDropdown() {
  const sel = document.getElementById('addWatchlistSelect');
  const existing = new Set(watchlist.map(w => w.coinId));
  const available = allCoins.filter(c => !existing.has(c.coinId));

  sel.innerHTML = available.length
    ? available.map(c => `<option value="${escapeHtml(c.coinId)}">${escapeHtml(c.name)} (${escapeHtml(c.symbol)})</option>`).join('')
    : `<option value="">All coins watchlisted</option>`;
  document.getElementById('addWatchlistBtn').disabled = available.length === 0;
}

function renderTable() {
  const tbody = document.getElementById('watchlistTableBody');
  if (!watchlist.length) {
    tbody.innerHTML = `
      <tr>
        <td colspan="7">
          <div class="empty-state">
            <div class="empty-state-title">Your watchlist is empty</div>
            <p>Add coins from the dropdown above or star them on the Market page.</p>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = watchlist.map(w => {
    const isHit = w.alertCondition === 'ABOVE'
      ? w.currentPriceInr >= w.targetPriceInr
      : w.currentPriceInr <= w.targetPriceInr;

    const statusBadge = isHit
      ? `<span class="badge badge-gain">Target Reached</span>`
      : `<span class="badge badge-neutral">${w.alertCondition === 'ABOVE' ? '↑ Above' : '↓ Below'} Target</span>`;

    return `
      <tr>
        <td>
          <div class="coin-cell">
            ${coinBadgeHtml(w)}
            <div>
              <div class="coin-name">${escapeHtml(w.name)}</div>
              <div class="coin-symbol">${escapeHtml(w.symbol)}</div>
            </div>
          </div>
        </td>
        <td class="align-right num"><strong>${formatInr(w.currentPriceInr)}</strong></td>
        <td class="align-right"><span class="badge ${pnlBadgeClass(w.change24hPct)}">${formatPct(w.change24hPct)}</span></td>
        <td class="align-right">${buildSparklineSvg(w.sparkline7d, w.change7dPct >= 0)}</td>
        <td class="align-right num">
          <span>${formatInr(w.targetPriceInr)}</span>
        </td>
        <td>${statusBadge}</td>
        <td class="align-right">
          <div style="display:inline-flex;gap:6px;">
            <button class="btn btn-ghost btn-sm" data-alert="${escapeHtml(w.coinId)}">Set Target</button>
            <a href="./transactions.html?action=add&coin=${encodeURIComponent(w.coinId)}" class="btn btn-secondary btn-sm">+ Buy</a>
            <button class="btn btn-danger btn-sm" data-remove="${escapeHtml(w.coinId)}">Remove</button>
          </div>
        </td>
      </tr>
    `;
  }).join('');

  tbody.querySelectorAll('button[data-alert]').forEach(btn => {
    btn.addEventListener('click', () => {
      const item = watchlist.find(w => w.coinId === btn.dataset.alert);
      if (!item) return;
      document.getElementById('alertCoinId').value = item.coinId;
      document.getElementById('alertCondition').value = item.alertCondition;
      document.getElementById('alertTargetPrice').value = item.targetPriceInr;
      document.getElementById('alertModalTitle').textContent = `${item.name} (${item.symbol}) Price Target`;
      openModal('alertModal');
    });
  });

  tbody.querySelectorAll('button[data-remove]').forEach(btn => {
    btn.addEventListener('click', async () => {
      try {
        await apiClient.toggleWatchlist(btn.dataset.remove);
        showToast('Removed from watchlist', 'info');
        await loadWatchlist();
      } catch (err) {
        showToast(err.message || 'Failed to remove coin', 'error');
      }
    });
  });
}

async function init() {
  await initAppShell({
    activePage: 'watchlist',
    title: 'Watchlist & Alerts',
    subtitle: 'Track favourite cryptocurrencies and INR price targets',
    actionsHtml: `
      <button class="btn btn-secondary btn-sm" id="refreshWatchlistBtn">Refresh Prices</button>
      <a href="./market.html" class="btn btn-primary btn-sm">Browse Market</a>
    `
  });

  document.getElementById('refreshWatchlistBtn')?.addEventListener('click', async () => {
    const btn = document.getElementById('refreshWatchlistBtn');
    btn.disabled = true;
    try {
      await apiClient.refreshMarketPrices();
      await loadWatchlist();
      showToast('Watchlist prices refreshed', 'success');
    } finally {
      btn.disabled = false;
    }
  });

  document.getElementById('addWatchlistBtn')?.addEventListener('click', async () => {
    const coinId = document.getElementById('addWatchlistSelect').value;
    if (!coinId) return;
    try {
      await apiClient.toggleWatchlist(coinId);
      showToast('Added to watchlist', 'success');
      await loadWatchlist();
    } catch (err) {
      showToast(err.message || 'Failed to add coin to watchlist', 'error');
    }
  });

  document.getElementById('closeAlertModalBtn')?.addEventListener('click', () => closeModal('alertModal'));
  document.getElementById('cancelAlertModalBtn')?.addEventListener('click', () => closeModal('alertModal'));

  document.getElementById('alertForm')?.addEventListener('submit', async e => {
    e.preventDefault();
    const coinId = document.getElementById('alertCoinId').value;
    const condition = document.getElementById('alertCondition').value;
    const target = Number(document.getElementById('alertTargetPrice').value);
    try {
      await apiClient.updateWatchlistAlert(coinId, target, condition);
      closeModal('alertModal');
      showToast('Price target updated', 'success');
      await loadWatchlist();
    } catch (err) {
      showToast(err.message || 'Failed to update target', 'error');
    }
  });

  await loadWatchlist();
  startPeriodicRefresh(loadWatchlist);
}

init();
