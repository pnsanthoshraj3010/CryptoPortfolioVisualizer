import { APP_CONFIG } from '../config.js';

/**
 * ============================================================================
 * API CLIENT LAYER (Spring Boot REST Integration)
 * ============================================================================
 * Communicates with same-origin Spring Boot `/api/**` endpoints using
 * HTTP-only session cookies and Spring Security CSRF tokens (`XSRF-TOKEN`).
 */

function getCookie(name) {
  const match = document.cookie.match(new RegExp(`(^| )${name}=([^;]+)`));
  return match ? decodeURIComponent(match[2]) : null;
}

async function httpRequest(path, options = {}) {
  const { suppressAuthRedirect = false, ...fetchOptions } = options;
  const method = (fetchOptions.method || 'GET').toUpperCase();
  const headers = {
    'Content-Type': 'application/json',
    ...(fetchOptions.headers || {})
  };

  if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
    const xsrf = getCookie('XSRF-TOKEN');
    if (xsrf) {
      headers['X-XSRF-TOKEN'] = xsrf;
    }
  }

  let response;
  try {
    response = await fetch(`${APP_CONFIG.API_BASE_URL}${path}`, {
      credentials: 'include',
      ...fetchOptions,
      headers
    });
  } catch {
    throw new Error('Network error: unable to reach the server.');
  }

  if (response.status === 401) {
    if (!suppressAuthRedirect && !path.startsWith('/auth/')) {
      window.location.href = './login.html';
    }
    throw new Error('Authentication required. Please sign in.');
  }

  if (response.status === 204) return null;

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const fieldMsgs = payload.fieldErrors
      ? Object.values(payload.fieldErrors).filter(Boolean).join(' ')
      : '';
    throw new Error(fieldMsgs || payload.message || `Request failed (${response.status})`);
  }
  return payload;
}

export const apiClient = {
  async getSessionUser() {
    return httpRequest('/auth/me', { suppressAuthRedirect: true });
  },

  async login(credentials) {
    return httpRequest('/auth/login', {
      method: 'POST',
      body: JSON.stringify(credentials)
    });
  },

  async register(payload) {
    return httpRequest('/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload)
    });
  },

  async logout() {
    return httpRequest('/auth/logout', { method: 'POST', suppressAuthRedirect: true });
  },

  async getMarketCoins(query = '') {
    const qs = query ? `?query=${encodeURIComponent(query)}` : '';
    return httpRequest(`/market/coins${qs}`, { suppressAuthRedirect: true });
  },

  async refreshMarketPrices() {
    return httpRequest('/market/refresh', { method: 'POST', suppressAuthRedirect: true });
  },

  async getPortfolioSummary() {
    return httpRequest('/portfolio/summary');
  },

  async getPortfolioHistory(days = 30) {
    return httpRequest(`/portfolio/pnl/history?days=${days}`);
  },

  async getTransactions(filters = {}) {
    const params = new URLSearchParams();
    if (filters.coinId) params.set('coinId', filters.coinId);
    if (filters.txType) params.set('txType', filters.txType);
    if (filters.search) params.set('search', filters.search);
    const qs = params.toString();
    return httpRequest(`/transactions${qs ? '?' + qs : ''}`);
  },

  async createTransaction(payload) {
    return httpRequest('/transactions', {
      method: 'POST',
      body: JSON.stringify(payload)
    });
  },

  async updateTransaction(id, payload) {
    return httpRequest(`/transactions/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload)
    });
  },

  async deleteTransaction(id) {
    return httpRequest(`/transactions/${id}`, { method: 'DELETE' });
  },

  async getAssetAnalytics(coinId, days = 30) {
    return httpRequest(`/portfolio/holdings/${encodeURIComponent(coinId)}?days=${days}`);
  },

  async getWatchlist() {
    return httpRequest('/watchlist');
  },

  async getWatchlistOptional() {
    try {
      return await httpRequest('/watchlist', { suppressAuthRedirect: true });
    } catch {
      return [];
    }
  },

  async toggleWatchlist(coinId) {
    return httpRequest(`/watchlist/${encodeURIComponent(coinId)}`, { method: 'POST' });
  },

  async updateWatchlistAlert(coinId, targetPriceInr, alertCondition) {
    return httpRequest(`/watchlist/${encodeURIComponent(coinId)}/alert`, {
      method: 'PUT',
      body: JSON.stringify({ targetPriceInr, alertCondition })
    });
  }
};
