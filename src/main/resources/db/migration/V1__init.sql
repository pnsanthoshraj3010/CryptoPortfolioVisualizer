-- ============================================================================
-- V1__init.sql : PostgreSQL Schema for CryptoPortfolioVisualizer (INR)
-- ============================================================================

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    default_currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE assets (
    coin_id VARCHAR(100) PRIMARY KEY,
    symbol VARCHAR(20) NOT NULL,
    name VARCHAR(100) NOT NULL,
    market_cap_rank INTEGER,
    color VARCHAR(20) NOT NULL DEFAULT '#3b82f6',
    image_url TEXT
);

CREATE TABLE transactions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    coin_id VARCHAR(100) NOT NULL REFERENCES assets(coin_id),
    tx_type VARCHAR(10) NOT NULL CHECK (tx_type IN ('BUY', 'SELL')),
    quantity NUMERIC(19, 8) NOT NULL CHECK (quantity > 0),
    price_per_unit_inr NUMERIC(19, 4) NOT NULL CHECK (price_per_unit_inr >= 0),
    fee_inr NUMERIC(19, 4) NOT NULL DEFAULT 0 CHECK (fee_inr >= 0),
    executed_at TIMESTAMPTZ NOT NULL,
    notes VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_tx_user_coin_time
    ON transactions (user_id, coin_id, executed_at ASC, id ASC);

CREATE TABLE watchlist_items (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    coin_id VARCHAR(100) NOT NULL REFERENCES assets(coin_id),
    target_price_inr NUMERIC(19, 4) NOT NULL DEFAULT 0 CHECK (target_price_inr >= 0),
    alert_condition VARCHAR(10) NOT NULL DEFAULT 'ABOVE' CHECK (alert_condition IN ('ABOVE', 'BELOW')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_watchlist_user_coin UNIQUE (user_id, coin_id)
);

CREATE TABLE price_cache (
    coin_id VARCHAR(100) PRIMARY KEY REFERENCES assets(coin_id) ON DELETE CASCADE,
    current_price_inr NUMERIC(19, 4) NOT NULL,
    change_24h_pct NUMERIC(10, 4) NOT NULL DEFAULT 0,
    change_7d_pct NUMERIC(10, 4) NOT NULL DEFAULT 0,
    market_cap_inr NUMERIC(24, 2) NOT NULL DEFAULT 0,
    volume_24h_inr NUMERIC(24, 2) NOT NULL DEFAULT 0,
    high_24h_inr NUMERIC(19, 4) NOT NULL DEFAULT 0,
    low_24h_inr NUMERIC(19, 4) NOT NULL DEFAULT 0,
    fetched_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Seed supported top cryptocurrency metadata (prices fetched dynamically via CoinGecko)
INSERT INTO assets (coin_id, symbol, name, market_cap_rank, color) VALUES
    ('bitcoin', 'BTC', 'Bitcoin', 1, '#f7931a'),
    ('ethereum', 'ETH', 'Ethereum', 2, '#627eea'),
    ('binancecoin', 'BNB', 'BNB', 4, '#f3ba2f'),
    ('solana', 'SOL', 'Solana', 5, '#14f195'),
    ('ripple', 'XRP', 'XRP', 6, '#38bdf8'),
    ('dogecoin', 'DOGE', 'Dogecoin', 8, '#c2a633'),
    ('cardano', 'ADA', 'Cardano', 9, '#3b82f6'),
    ('chainlink', 'LINK', 'Chainlink', 12, '#2a5ada'),
    ('avalanche-2', 'AVAX', 'Avalanche', 13, '#e84142'),
    ('polkadot', 'DOT', 'Polkadot', 16, '#e6007a')
ON CONFLICT (coin_id) DO NOTHING;
