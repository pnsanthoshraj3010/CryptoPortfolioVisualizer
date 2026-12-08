import { apiClient } from '../services/apiClient.js';
import {
  formatInr,
  formatSignedInr,
  formatPct,
  formatQty,
  pnlClass,
  pnlBadgeClass,
  escapeHtml
} from '../utils/format.js';
import { initAppShell, showToast, coinBadgeHtml, updatePriceFeedStatus, startPeriodicRefresh } from '../utils/ui.js';
import { renderPortfolioLineChart, renderAllocationDoughnut } from '../utils/charts.js';

let lineChartInstance = null;
let doughnutChartInstance = null;
let activeDays = 30;

async function loadDashboard() {
  const tbody = document.getElementById('holdingsTableBody');
  try {
    const [portfolio, history] = await Promise.all([
      apiClient.getPortfolioSummary(),
      apiClient.getPortfolioHistory(activeDays)
    ]);

    renderKpis(portfolio);
    renderLineChart(history);
    renderAllocation(portfolio.holdings);
    renderHoldingsTable(portfolio.holdings);
    updatePriceFeedStatus(portfolio.lastUpdated, portfolio.stalePrices);
  } catch (err) {
    if (tbody) {
      tbody.innerHTML = `
        <tr>
          <td colspan="8">
            <div class="empty-state">
              <div class="empty-state-title">Unable to load portfolio</div>
              <p>${escapeHtml(err.message || 'Please check your connection and try again.')}</p>
              <button class="btn btn-secondary btn-sm" id="retryDashboardBtn">Retry</button>
            </div>
          </td>
        </tr>
      `;
      document.getElementById('retryDashboardBtn')?.addEventListener('click', loadDashboard);
    }
    showToast(err.message || 'Failed to load portfolio data', 'error');
  }
}

function renderKpis(portfolio) {
  const { summary, holdings } = portfolio;
  const activeCount = holdings.filter(h => h.heldQuantity > 0).length;

  document.getElementById('kpiTotalBalance').textContent = formatInr(summary.totalBalanceInr);
  document.getElementById('kpi24hChange').innerHTML = `
    <span class="badge ${pnlBadgeClass(summary.change24hPct)}">${formatPct(summary.change24hPct)}</span>
    <span class="num ${pnlClass(summary.change24hInr)}">${formatSignedInr(summary.change24hInr)} (24h)</span>
  `;

  document.getElementById('kpiInvested').textContent = formatInr(summary.investedAmountInr);
  document.getElementById('kpiCurrentValue').textContent = formatInr(summary.currentValueInr);
  document.getElementById('kpiAssetCount').textContent = `${activeCount} active ${activeCount === 1 ? 'asset' : 'assets'} tracked`;

  const netEl = document.getElementById('kpiNetPnl');
  netEl.textContent = formatSignedInr(summary.netPnlInr);
  netEl.className = `kpi-value ${pnlClass(summary.netPnlInr)}`;

  document.getElementById('kpiReturnSummary').innerHTML = `
    <span class="badge ${pnlBadgeClass(summary.returnPct)}">${formatPct(summary.returnPct)}</span>
    <span>Realised: <strong class="num ${pnlClass(summary.realisedPnlInr)}">${formatSignedInr(summary.realisedPnlInr)}</strong></span>
  `;
}

function renderLineChart(history) {
  const canvas = document.getElementById('portfolioLineChart');
  if (!canvas) return;
  lineChartInstance = renderPortfolioLineChart(canvas, history, lineChartInstance);
}

function renderAllocation(holdings) {
  const canvas = document.getElementById('allocationDoughnutChart');
  const legendEl = document.getElementById('allocationLegend');
  const active = holdings.filter(h => h.currentValueInr > 0);

  if (canvas) {
    doughnutChartInstance = renderAllocationDoughnut(canvas, active, doughnutChartInstance);
  }

  if (!legendEl) return;
  if (active.length === 0) {
    legendEl.innerHTML = `<p class="text-muted" style="margin:0;text-align:center;">No active holdings yet.</p>`;
    return;
  }

  const total = active.reduce((s, h) => s + h.currentValueInr, 0);
  legendEl.innerHTML = active.map(h => {
    const share = total > 0 ? ((h.currentValueInr / total) * 100).toFixed(1) : '0.0';
    return `
      <div class="legend-row">
        <div class="legend-left">
          <span class="legend-dot" style="background:${escapeHtml(h.color || '#3b82f6')};"></span>
          <span><strong>${escapeHtml(h.symbol)}</strong> <span class="text-muted">${escapeHtml(h.name)}</span></span>
        </div>
        <div class="num">
          <span class="text-secondary">${share}%</span>
          <strong style="margin-left:8px;">${formatInr(h.currentValueInr)}</strong>
        </div>
      </div>
    `;
  }).join('');
}

function renderHoldingsTable(holdings) {
  const tbody = document.getElementById('holdingsTableBody');
  if (!tbody) return;

  if (holdings.length === 0) {
    tbody.innerHTML = `
      <tr>
        <td colspan="8">
          <div class="empty-state">
            <div class="empty-state-title">No holdings recorded</div>
            <p>Add your first Buy transaction to visualize your INR portfolio and P/L.</p>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = holdings.map(h => `
    <tr class="clickable-row" data-coin="${escapeHtml(h.coinId)}">
      <td>
        <div class="coin-cell">
          ${coinBadgeHtml(h)}
          <div>
            <div class="coin-name">${escapeHtml(h.name)}</div>
            <div class="coin-symbol">${escapeHtml(h.symbol)}</div>
          </div>
        </div>
      </td>
      <td class="align-right mono">${formatQty(h.heldQuantity)} ${escapeHtml(h.symbol)}</td>
      <td class="align-right num">${h.heldQuantity > 0 ? formatInr(h.avgBuyPriceInr) : '—'}</td>
      <td class="align-right num">${formatInr(h.currentPriceInr)}</td>
      <td class="align-right">
        <span class="badge ${pnlBadgeClass(h.change24hPct)}">${formatPct(h.change24hPct)}</span>
      </td>
      <td class="align-right num"><strong>${formatInr(h.currentValueInr)}</strong></td>
      <td class="align-right num">
        <div class="${pnlClass(h.unrealisedPnlInr)}"><strong>${formatSignedInr(h.unrealisedPnlInr)}</strong></div>
        <div class="text-muted" style="font-size:11px;">${formatPct(h.unrealisedPnlPct)}</div>
      </td>
      <td class="align-right num ${pnlClass(h.realisedPnlInr)}">
        <strong>${formatSignedInr(h.realisedPnlInr)}</strong>
      </td>
    </tr>
  `).join('');

  tbody.querySelectorAll('tr[data-coin]').forEach(row => {
    row.addEventListener('click', () => {
      window.location.href = `./analytics.html?coin=${encodeURIComponent(row.dataset.coin)}`;
    });
  });
}

async function init() {
  await initAppShell({
    activePage: 'dashboard',
    title: 'Portfolio Overview',
    subtitle: 'Real-time INR valuation, allocation & weighted-average P/L summary',
    actionsHtml: `
      <button class="btn btn-secondary btn-sm" id="refreshDashboardBtn">Refresh Prices</button>
      <a href="./transactions.html?action=add" class="btn btn-primary btn-sm">+ Log Trade</a>
    `
  });

  document.getElementById('refreshDashboardBtn')?.addEventListener('click', async () => {
    const btn = document.getElementById('refreshDashboardBtn');
    btn.disabled = true;
    try {
      const meta = await apiClient.refreshMarketPrices();
      await loadDashboard();
      if (meta?.rateLimited) {
        showToast('CoinGecko rate limit active; showing cached INR prices', 'info');
      } else {
        showToast('Live INR prices refreshed', 'success');
      }
    } finally {
      btn.disabled = false;
    }
  });

  document.querySelectorAll('#historyTimeframes .segmented-btn').forEach(btn => {
    btn.addEventListener('click', async () => {
      document.querySelectorAll('#historyTimeframes .segmented-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      activeDays = Number(btn.dataset.days);
      const history = await apiClient.getPortfolioHistory(activeDays);
      renderLineChart(history);
    });
  });

  await loadDashboard();
  startPeriodicRefresh(loadDashboard);
}

init();
