import { apiClient } from '../services/apiClient.js';
import {
  formatInr,
  formatCompactInr,
  formatPct,
  pnlBadgeClass,
  escapeHtml
} from '../utils/format.js';
import { initAppShell, showToast, coinBadgeHtml, updatePriceFeedStatus, startPeriodicRefresh } from '../utils/ui.js';
import { buildSparklineSvg } from '../utils/charts.js';

let allCoins = [];
let watchlistSet = new Set();
let activeFilter = 'all';
let searchQuery = '';
let searchTimer = null;

async function loadMarket() {
  const tbody = document.getElementById('marketTableBody');
  try {
    const [coins, watchlist] = await Promise.all([
      apiClient.getMarketCoins(searchQuery),
      apiClient.getWatchlistOptional()
    ]);

    allCoins = coins;
    watchlistSet = new Set(watchlist.map(w => w.coinId));

    const anyStale = coins.some(c => c.stale);
    const latestTs = coins
      .map(c => c.lastUpdated)
      .filter(Boolean)
      .sort()
      .pop() || new Date().toISOString();

    updatePriceFeedStatus(latestTs, anyStale);
    renderHighlights();
    renderTable();
  } catch (err) {
    if (tbody) {
      tbody.innerHTML = `
        <tr>
          <td colspan="9">
            <div class="empty-state">
              <div class="empty-state-title">Unable to load market feed</div>
              <p>${escapeHtml(err.message || 'External market feed unavailable.')}</p>
              <button class="btn btn-secondary btn-sm" id="retryMarketBtn">Retry</button>
            </div>
          </td>
        </tr>
      `;
      document.getElementById('retryMarketBtn')?.addEventListener('click', loadMarket);
    }
    showToast(err.message || 'Unable to load market feed', 'error');
  }
}

function renderHighlights() {
  if (!allCoins.length) return;
  const topGainer = [...allCoins].sort((a, b) => b.change24hPct - a.change24hPct)[0];
  const btc = allCoins.find(c => c.coinId === 'bitcoin') || allCoins[0];

  document.getElementById('marketTopGainer').textContent = `${topGainer.name} (${topGainer.symbol})`;
  document.getElementById('marketTopGainerMeta').innerHTML = `
    <span class="badge badge-gain">${formatPct(topGainer.change24hPct)}</span>
    <span class="num">${formatInr(topGainer.currentPriceInr)}</span>
  `;

  document.getElementById('marketBtcPrice').textContent = formatInr(btc.currentPriceInr);
  document.getElementById('marketBtcMeta').innerHTML = `
    <span class="badge ${pnlBadgeClass(btc.change24hPct)}">${formatPct(btc.change24hPct)}</span>
    <span>24h Range: ${formatCompactInr(btc.low24hInr)} – ${formatCompactInr(btc.high24hInr)}</span>
  `;

  document.getElementById('marketCoinCount').textContent = String(allCoins.length);
}

function renderTable() {
  const tbody = document.getElementById('marketTableBody');
  let filtered = allCoins.filter(c => {
    const q = searchQuery.trim().toLowerCase();
    const matchesSearch = !q || c.name.toLowerCase().includes(q) || c.symbol.toLowerCase().includes(q);
    if (!matchesSearch) return false;
    if (activeFilter === 'gainers') return c.change24hPct > 0;
    if (activeFilter === 'losers') return c.change24hPct < 0;
    if (activeFilter === 'watchlist') return watchlistSet.has(c.coinId);
    return true;
  });

  if (filtered.length === 0) {
    tbody.innerHTML = `
      <tr>
        <td colspan="9">
          <div class="empty-state">
            <div class="empty-state-title">No matching cryptocurrencies</div>
            <p>Try clearing your search term or switching market filters.</p>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = filtered.map(c => {
    const isStarred = watchlistSet.has(c.coinId);
    return `
      <tr>
        <td>
          <button class="star-btn ${isStarred ? 'starred' : ''}" data-star="${escapeHtml(c.coinId)}" title="${isStarred ? 'Remove from Watchlist' : 'Add to Watchlist'}" aria-label="Toggle Watchlist">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="${isStarred ? 'currentColor' : 'none'}" stroke="currentColor" stroke-width="2">
              <polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/>
            </svg>
          </button>
        </td>
        <td class="text-muted num">${c.rank}</td>
        <td>
          <div class="coin-cell">
            ${coinBadgeHtml(c)}
            <div>
              <div class="coin-name">${escapeHtml(c.name)}</div>
              <div class="coin-symbol">${escapeHtml(c.symbol)}</div>
            </div>
          </div>
        </td>
        <td class="align-right num"><strong>${formatInr(c.currentPriceInr)}</strong></td>
        <td class="align-right"><span class="badge ${pnlBadgeClass(c.change24hPct)}">${formatPct(c.change24hPct)}</span></td>
        <td class="align-right"><span class="badge ${pnlBadgeClass(c.change7dPct)}">${formatPct(c.change7dPct)}</span></td>
        <td class="align-right">${buildSparklineSvg(c.sparkline7d, c.change7dPct >= 0)}</td>
        <td class="align-right num text-secondary">${formatCompactInr(c.marketCapInr)}</td>
        <td class="align-right">
          <div style="display:inline-flex;gap:6px;">
            <a href="./analytics.html?coin=${encodeURIComponent(c.coinId)}" class="btn btn-ghost btn-sm">Chart</a>
            <a href="./transactions.html?action=add&coin=${encodeURIComponent(c.coinId)}" class="btn btn-secondary btn-sm">+ Buy</a>
          </div>
        </td>
      </tr>
    `;
  }).join('');

  tbody.querySelectorAll('button[data-star]').forEach(btn => {
    btn.addEventListener('click', async () => {
      const coinId = btn.dataset.star;
      try {
        const res = await apiClient.toggleWatchlist(coinId);
        if (res.starred) {
          watchlistSet.add(coinId);
          showToast('Added to Watchlist', 'success');
        } else {
          watchlistSet.delete(coinId);
          showToast('Removed from Watchlist', 'info');
        }
        renderTable();
      } catch (err) {
        showToast(err.message || 'Please sign in to manage your watchlist', 'error');
      }
    });
  });
}

async function init() {
  await initAppShell({
    activePage: 'market',
    title: 'Cryptocurrency Market',
    subtitle: 'Live CoinGecko INR prices, market cap & 24h momentum',
    requireAuth: false,
    actionsHtml: `
      <button class="btn btn-secondary btn-sm" id="refreshMarketBtn">Refresh Prices</button>
      <a href="./watchlist.html" class="btn btn-primary btn-sm">Watchlist</a>
    `
  });

  document.getElementById('refreshMarketBtn')?.addEventListener('click', async () => {
    const btn = document.getElementById('refreshMarketBtn');
    btn.disabled = true;
    try {
      const meta = await apiClient.refreshMarketPrices();
      await loadMarket();
      if (meta?.rateLimited) {
        showToast('CoinGecko rate limit active; showing cached INR prices', 'info');
      } else {
        showToast('Market prices refreshed', 'success');
      }
    } finally {
      btn.disabled = false;
    }
  });

  document.getElementById('marketSearchInput')?.addEventListener('input', e => {
    searchQuery = e.target.value;
    renderTable();
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
      loadMarket();
    }, 350);
  });

  document.querySelectorAll('#marketFilterTabs .segmented-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#marketFilterTabs .segmented-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      activeFilter = btn.dataset.filter;
      renderTable();
    });
  });

  await loadMarket();
  startPeriodicRefresh(loadMarket);
}

init();
