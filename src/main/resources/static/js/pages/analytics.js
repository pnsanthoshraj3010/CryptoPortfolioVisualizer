import { apiClient } from '../services/apiClient.js';
import {
  formatInr,
  formatSignedInr,
  formatPct,
  formatQty,
  formatDateTime,
  pnlClass,
  pnlBadgeClass,
  escapeHtml
} from '../utils/format.js';
import { initAppShell, showToast, updatePriceFeedStatus, startPeriodicRefresh } from '../utils/ui.js';
import { renderCoinHistoryChart, renderPnlComparisonBar } from '../utils/charts.js';

let selectedCoinId = 'bitcoin';
let selectedDays = 30;
let priceChartInstance = null;
let pnlBarInstance = null;

async function loadAnalytics() {
  const tbody = document.getElementById('fifoLotsBody');
  try {
    const [portfolio, assetData] = await Promise.all([
      apiClient.getPortfolioSummary(),
      apiClient.getAssetAnalytics(selectedCoinId, selectedDays)
    ]);

    renderAssetKpis(assetData);
    renderCharts(assetData, portfolio.holdings);
    renderFifoLots(assetData);
    updatePriceFeedStatus(assetData.coin?.lastUpdated || portfolio.lastUpdated, assetData.coin?.stale || portfolio.stalePrices);
  } catch (err) {
    if (tbody) {
      tbody.innerHTML = `
        <tr>
          <td colspan="7">
            <div class="empty-state">
              <div class="empty-state-title">Unable to load analytics</div>
              <p>${escapeHtml(err.message || 'Please try again.')}</p>
              <button class="btn btn-secondary btn-sm" id="retryAnalyticsBtn">Retry</button>
            </div>
          </td>
        </tr>
      `;
      document.getElementById('retryAnalyticsBtn')?.addEventListener('click', loadAnalytics);
    }
    showToast(err.message || 'Failed to load analytics', 'error');
  }
}

function renderAssetKpis({ coin, holding }) {
  document.getElementById('anCoinSymbol').textContent = coin.symbol;
  document.getElementById('anPriceChartTitle').textContent = `${coin.name} (${coin.symbol}) Price History`;

  const heldQty = holding?.heldQuantity || 0;
  const heldValue = holding?.currentValueInr || 0;
  const avgBuy = holding?.avgBuyPriceInr || 0;
  const unrealised = holding?.unrealisedPnlInr || 0;
  const unrealisedPct = holding?.unrealisedPnlPct || 0;
  const realised = holding?.realisedPnlInr || 0;
  const fees = holding?.totalFeesInr || 0;

  document.getElementById('anHeldValue').textContent = formatInr(heldValue);
  document.getElementById('anHeldQty').textContent = `${formatQty(heldQty)} ${coin.symbol}`;

  document.getElementById('anAvgBuy').textContent = heldQty > 0 ? formatInr(avgBuy) : '—';
  document.getElementById('anLivePrice').textContent = `Live: ${formatInr(coin.currentPriceInr)}`;

  const unEl = document.getElementById('anUnrealisedPnl');
  unEl.textContent = formatSignedInr(unrealised);
  unEl.className = `kpi-value ${pnlClass(unrealised)}`;

  const pctBadge = document.getElementById('anUnrealisedPctBadge');
  pctBadge.textContent = formatPct(unrealisedPct);
  pctBadge.className = `badge ${pnlBadgeClass(unrealisedPct)}`;

  const relEl = document.getElementById('anRealisedPnl');
  relEl.textContent = formatSignedInr(realised);
  relEl.className = `kpi-value ${pnlClass(realised)}`;

  document.getElementById('anFeesTotal').textContent = `Fees paid: ${formatInr(fees)}`;
}

function renderCharts({ coin, holding, chartPoints }, allHoldings) {
  const historyCanvas = document.getElementById('coinHistoryChart');
  if (historyCanvas) {
    priceChartInstance = renderCoinHistoryChart(
      historyCanvas,
      chartPoints,
      holding?.avgBuyPriceInr || 0,
      coin.symbol,
      priceChartInstance
    );
  }

  const pnlCanvas = document.getElementById('pnlComparisonChart');
  if (pnlCanvas) {
    pnlBarInstance = renderPnlComparisonBar(pnlCanvas, allHoldings, pnlBarInstance);
  }
}

function renderFifoLots({ coin, holding }) {
  const tbody = document.getElementById('fifoLotsBody');
  const lots = holding?.openLots || [];

  if (!lots.length && holding && Number(holding.heldQuantity) > 0) {
    tbody.innerHTML = `
      <tr>
        <td class="text-secondary">Weighted-Average Pool</td>
        <td class="align-right mono">${formatQty(holding.totalBoughtQty)} ${escapeHtml(coin.symbol)}</td>
        <td class="align-right mono"><strong>${formatQty(holding.heldQuantity)} ${escapeHtml(coin.symbol)}</strong></td>
        <td class="align-right num">${formatInr(holding.avgBuyPriceInr)}</td>
        <td class="align-right num">${formatInr(holding.investedCostInr)}</td>
        <td class="align-right num">${formatInr(holding.currentValueInr)}</td>
        <td class="align-right num">
          <span class="${pnlClass(holding.unrealisedPnlInr)}"><strong>${formatSignedInr(holding.unrealisedPnlInr)}</strong></span>
          <span class="text-muted" style="font-size:11px;margin-left:4px;">(${formatPct(holding.unrealisedPnlPct)})</span>
        </td>
      </tr>
    `;
    return;
  }

  if (!lots.length) {
    tbody.innerHTML = `
      <tr>
        <td colspan="7">
          <div class="empty-state">
            <div class="empty-state-title">No active ${escapeHtml(coin.symbol)} position</div>
            <p>You currently hold 0 ${escapeHtml(coin.symbol)} or all prior units have been sold.</p>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = lots.map(lot => {
    const currentVal = lot.remainingQuantity * coin.currentPriceInr;
    const lotPnl = currentVal - lot.remainingCostInr;
    const lotPct = lot.remainingCostInr > 0 ? (lotPnl / lot.remainingCostInr) * 100 : 0;

    return `
      <tr>
        <td class="text-secondary">${formatDateTime(lot.executedAt)}</td>
        <td class="align-right mono">${formatQty(lot.originalQuantity)} ${escapeHtml(coin.symbol)}</td>
        <td class="align-right mono"><strong>${formatQty(lot.remainingQuantity)} ${escapeHtml(coin.symbol)}</strong></td>
        <td class="align-right num">${formatInr(lot.unitCostInr)}</td>
        <td class="align-right num">${formatInr(lot.remainingCostInr)}</td>
        <td class="align-right num">${formatInr(currentVal)}</td>
        <td class="align-right num">
          <span class="${pnlClass(lotPnl)}"><strong>${formatSignedInr(lotPnl)}</strong></span>
          <span class="text-muted" style="font-size:11px;margin-left:4px;">(${formatPct(lotPct)})</span>
        </td>
      </tr>
    `;
  }).join('');
}

async function init() {
  await initAppShell({
    activePage: 'analytics',
    title: 'Analytics & P/L Breakdown',
    subtitle: 'Weighted-average cost basis, realised vs. unrealised gains & price curves',
    actionsHtml: `<button class="btn btn-secondary btn-sm" id="refreshAnalyticsBtn">Refresh Prices</button>`
  });

  document.getElementById('refreshAnalyticsBtn')?.addEventListener('click', async () => {
    const btn = document.getElementById('refreshAnalyticsBtn');
    btn.disabled = true;
    try {
      await apiClient.refreshMarketPrices();
      await loadAnalytics();
      showToast('Analytics refreshed', 'success');
    } finally {
      btn.disabled = false;
    }
  });

  const coins = await apiClient.getMarketCoins();
  const selectEl = document.getElementById('analyticsCoinSelect');
  coins.forEach(c => {
    const opt = document.createElement('option');
    opt.value = c.coinId;
    opt.textContent = `${c.name} (${c.symbol})`;
    selectEl.appendChild(opt);
  });

  const urlCoin = new URLSearchParams(window.location.search).get('coin');
  if (urlCoin && coins.some(c => c.coinId === urlCoin)) {
    selectedCoinId = urlCoin;
  } else if (coins.length > 0 && !coins.some(c => c.coinId === selectedCoinId)) {
    selectedCoinId = coins[0].coinId;
  }
  selectEl.value = selectedCoinId;

  selectEl.addEventListener('change', () => {
    selectedCoinId = selectEl.value;
    loadAnalytics();
  });

  document.querySelectorAll('#analyticsTimeframes .segmented-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#analyticsTimeframes .segmented-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      selectedDays = Number(btn.dataset.days);
      loadAnalytics();
    });
  });

  await loadAnalytics();
  startPeriodicRefresh(loadAnalytics);
}

init();
