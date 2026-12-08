import { APP_CONFIG } from '../config.js';

const inrStandard = new Intl.NumberFormat(APP_CONFIG.LOCALE, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
});

const inrPrecise = new Intl.NumberFormat(APP_CONFIG.LOCALE, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 4
});

export function formatInr(value) {
  const num = Number(value || 0);
  const abs = Math.abs(num);
  if (abs > 0 && abs < 1000) {
    return inrPrecise.format(num);
  }
  return inrStandard.format(num);
}

export function formatSignedInr(value) {
  const num = Number(value || 0);
  if (num > 0) return `+${formatInr(num)}`;
  if (num < 0) return `-${formatInr(Math.abs(num))}`;
  return formatInr(0);
}

export function formatCompactInr(value) {
  const num = Number(value || 0);
  const abs = Math.abs(num);
  const sign = num < 0 ? '-' : '';
  if (abs >= 1e12) return `${sign}₹${(abs / 1e12).toFixed(2)}T`;
  if (abs >= 1e7) return `${sign}₹${(abs / 1e7).toFixed(2)} Cr`;
  if (abs >= 1e5) return `${sign}₹${(abs / 1e5).toFixed(2)} L`;
  if (abs >= 1e3) return `${sign}₹${(abs / 1e3).toFixed(1)}K`;
  return formatInr(num);
}

export function formatPct(value) {
  const num = Number(value || 0);
  const sign = num > 0 ? '+' : '';
  return `${sign}${num.toFixed(2)}%`;
}

export function formatQty(value) {
  const num = Number(value || 0);
  if (num === 0) return '0';
  return num.toLocaleString('en-US', {
    minimumFractionDigits: 0,
    maximumFractionDigits: 6
  });
}

export function formatDateTime(isoString) {
  if (!isoString) return '—';
  return new Date(isoString).toLocaleString(APP_CONFIG.LOCALE, {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  });
}

export function formatShortDate(isoString) {
  if (!isoString) return '—';
  return new Date(isoString).toLocaleDateString(APP_CONFIG.LOCALE, {
    day: '2-digit',
    month: 'short'
  });
}

export function pnlClass(value) {
  const num = Number(value || 0);
  if (num > 0) return 'text-gain';
  if (num < 0) return 'text-loss';
  return 'text-secondary';
}

export function pnlBadgeClass(value) {
  const num = Number(value || 0);
  if (num > 0) return 'badge-gain';
  if (num < 0) return 'badge-loss';
  return 'badge-neutral';
}

export function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}
