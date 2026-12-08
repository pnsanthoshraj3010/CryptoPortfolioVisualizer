/**
 * Application Configuration
 *
 * Served from Spring Boot (`/api/**`). Flip USE_SAMPLE_DATA to `true`
 * if previewing static files offline without the Spring Boot server.
 */
export const APP_CONFIG = Object.freeze({
  APP_NAME: 'CryptoPulse',
  APP_TAGLINE: 'INR Portfolio & P/L Visualizer',
  DEFAULT_CURRENCY: 'INR',
  LOCALE: 'en-IN',
  API_BASE_URL: '/api',
  AUTO_REFRESH_MS: 60000,
  STORAGE_KEYS: {
    SIDEBAR_COLLAPSED: 'cpv_sidebar_collapsed'
  }
});
