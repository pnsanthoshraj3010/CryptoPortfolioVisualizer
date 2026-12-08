import { formatCompactInr, formatInr, formatShortDate } from './format.js';

function configureChartDefaults() {
  if (!window.Chart) return;
  window.Chart.defaults.color = '#94a3b8';
  window.Chart.defaults.font.family = "'Inter', -apple-system, BlinkMacSystemFont, sans-serif";
  window.Chart.defaults.font.size = 12;
  window.Chart.defaults.plugins.tooltip.backgroundColor = '#0f172a';
  window.Chart.defaults.plugins.tooltip.borderColor = 'rgba(148, 163, 184, 0.25)';
  window.Chart.defaults.plugins.tooltip.borderWidth = 1;
  window.Chart.defaults.plugins.tooltip.padding = 10;
  window.Chart.defaults.plugins.tooltip.cornerRadius = 8;
}

export function renderPortfolioLineChart(canvas, points, existingChart = null) {
  configureChartDefaults();
  if (existingChart) existingChart.destroy();

  const ctx = canvas.getContext('2d');
  const gradient = ctx.createLinearGradient(0, 0, 0, 290);
  gradient.addColorStop(0, 'rgba(59, 130, 246, 0.32)');
  gradient.addColorStop(1, 'rgba(59, 130, 246, 0.0)');

  return new window.Chart(ctx, {
    type: 'line',
    data: {
      labels: points.map(p => formatShortDate(p.date)),
      datasets: [
        {
          label: 'Portfolio Value',
          data: points.map(p => p.valueInr),
          borderColor: '#3b82f6',
          backgroundColor: gradient,
          borderWidth: 2.5,
          fill: true,
          tension: 0.35,
          pointRadius: 0,
          pointHoverRadius: 5,
          pointHoverBackgroundColor: '#60a5fa'
        },
        {
          label: 'Invested Capital',
          data: points.map(p => p.investedInr),
          borderColor: 'rgba(148, 163, 184, 0.5)',
          borderDash: [5, 5],
          borderWidth: 1.5,
          fill: false,
          tension: 0.35,
          pointRadius: 0,
          pointHoverRadius: 4
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: 'index', intersect: false },
      plugins: {
        legend: {
          display: true,
          position: 'top',
          align: 'end',
          labels: { boxWidth: 10, usePointStyle: true, pointStyle: 'circle' }
        },
        tooltip: {
          callbacks: {
            label: ctxItem => ` ${ctxItem.dataset.label}: ${formatInr(ctxItem.parsed.y)}`
          }
        }
      },
      scales: {
        x: {
          grid: { display: false },
          ticks: { maxTicksLimit: 7 }
        },
        y: {
          grid: { color: 'rgba(148, 163, 184, 0.08)' },
          ticks: {
            callback: val => formatCompactInr(val)
          }
        }
      }
    }
  });
}

export function renderAllocationDoughnut(canvas, holdings, existingChart = null) {
  configureChartDefaults();
  if (existingChart) existingChart.destroy();

  const active = holdings.filter(h => h.currentValueInr > 0);
  const ctx = canvas.getContext('2d');

  return new window.Chart(ctx, {
    type: 'doughnut',
    data: {
      labels: active.map(h => h.symbol),
      datasets: [
        {
          data: active.map(h => h.currentValueInr),
          backgroundColor: active.map(h => h.color || '#3b82f6'),
          borderColor: '#111827',
          borderWidth: 3,
          hoverOffset: 6
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: '68%',
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            label: ctxItem => {
              const total = active.reduce((s, a) => s + a.currentValueInr, 0);
              const val = ctxItem.parsed;
              const pct = total > 0 ? ((val / total) * 100).toFixed(1) : '0.0';
              return ` ${ctxItem.label}: ${formatInr(val)} (${pct}%)`;
            }
          }
        }
      }
    }
  });
}

export function renderCoinHistoryChart(canvas, points, avgBuyPriceInr, symbol, existingChart = null) {
  configureChartDefaults();
  if (existingChart) existingChart.destroy();

  const ctx = canvas.getContext('2d');
  const gradient = ctx.createLinearGradient(0, 0, 0, 290);
  gradient.addColorStop(0, 'rgba(14, 165, 233, 0.28)');
  gradient.addColorStop(1, 'rgba(14, 165, 233, 0.0)');

  const datasets = [
    {
      label: `${symbol} Price (INR)`,
      data: points.map(p => p.priceInr),
      borderColor: '#0ea5e9',
      backgroundColor: gradient,
      borderWidth: 2.5,
      fill: true,
      tension: 0.3,
      pointRadius: 0,
      pointHoverRadius: 5
    }
  ];

  if (avgBuyPriceInr > 0) {
    datasets.push({
      label: 'Your Avg Buy Price',
      data: points.map(() => avgBuyPriceInr),
      borderColor: '#10b981',
      borderDash: [6, 4],
      borderWidth: 1.8,
      fill: false,
      pointRadius: 0
    });
  }

  return new window.Chart(ctx, {
    type: 'line',
    data: {
      labels: points.map(p => formatShortDate(p.timestamp)),
      datasets
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: 'index', intersect: false },
      plugins: {
        legend: {
          position: 'top',
          align: 'end',
          labels: { boxWidth: 10, usePointStyle: true, pointStyle: 'circle' }
        },
        tooltip: {
          callbacks: {
            label: ctxItem => ` ${ctxItem.dataset.label}: ${formatInr(ctxItem.parsed.y)}`
          }
        }
      },
      scales: {
        x: { grid: { display: false }, ticks: { maxTicksLimit: 8 } },
        y: {
          grid: { color: 'rgba(148, 163, 184, 0.08)' },
          ticks: { callback: val => formatCompactInr(val) }
        }
      }
    }
  });
}

export function renderPnlComparisonBar(canvas, holdings, existingChart = null) {
  configureChartDefaults();
  if (existingChart) existingChart.destroy();

  const ctx = canvas.getContext('2d');
  return new window.Chart(ctx, {
    type: 'bar',
    data: {
      labels: holdings.map(h => h.symbol),
      datasets: [
        {
          label: 'Unrealised P/L',
          data: holdings.map(h => Math.round(h.unrealisedPnlInr)),
          backgroundColor: holdings.map(h => h.unrealisedPnlInr >= 0 ? 'rgba(16, 185, 129, 0.85)' : 'rgba(239, 68, 68, 0.85)'),
          borderRadius: 6
        },
        {
          label: 'Realised P/L',
          data: holdings.map(h => Math.round(h.realisedPnlInr)),
          backgroundColor: 'rgba(59, 130, 246, 0.8)',
          borderRadius: 6
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: {
          position: 'top',
          align: 'end',
          labels: { boxWidth: 10, usePointStyle: true, pointStyle: 'circle' }
        },
        tooltip: {
          callbacks: {
            label: ctxItem => ` ${ctxItem.dataset.label}: ${formatInr(ctxItem.parsed.y)}`
          }
        }
      },
      scales: {
        x: { grid: { display: false } },
        y: {
          grid: { color: 'rgba(148, 163, 184, 0.08)' },
          ticks: { callback: val => formatCompactInr(val) }
        }
      }
    }
  });
}

export function buildSparklineSvg(values, positive = true) {
  if (!values || values.length < 2) return '<span class="text-muted">—</span>';
  const width = 96;
  const height = 28;
  const min = Math.min(...values);
  const max = Math.max(...values);
  const range = max - min || 1;
  const points = values
    .map((v, i) => {
      const x = ((i / (values.length - 1)) * width).toFixed(1);
      const y = (height - 3 - ((v - min) / range) * (height - 6)).toFixed(1);
      return `${x},${y}`;
    })
    .join(' ');
  const stroke = positive ? '#10b981' : '#ef4444';
  return `<svg width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" aria-hidden="true">
    <polyline fill="none" stroke="${stroke}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" points="${points}"/>
  </svg>`;
}
