package com.cryptoviz.portfolio.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "price_cache")
public class PriceCache {

    @Id
    @Column(name = "coin_id", length = 100)
    private String coinId;

    @Column(name = "current_price_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal currentPriceInr = BigDecimal.ZERO;

    @Column(name = "change_24h_pct", nullable = false, precision = 10, scale = 4)
    private BigDecimal change24hPct = BigDecimal.ZERO;

    @Column(name = "change_7d_pct", nullable = false, precision = 10, scale = 4)
    private BigDecimal change7dPct = BigDecimal.ZERO;

    @Column(name = "market_cap_inr", nullable = false, precision = 24, scale = 2)
    private BigDecimal marketCapInr = BigDecimal.ZERO;

    @Column(name = "volume_24h_inr", nullable = false, precision = 24, scale = 2)
    private BigDecimal volume24hInr = BigDecimal.ZERO;

    @Column(name = "high_24h_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal high24hInr = BigDecimal.ZERO;

    @Column(name = "low_24h_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal low24hInr = BigDecimal.ZERO;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt = Instant.now();

    public String getCoinId() { return coinId; }
    public void setCoinId(String coinId) { this.coinId = coinId; }

    public BigDecimal getCurrentPriceInr() { return currentPriceInr; }
    public void setCurrentPriceInr(BigDecimal currentPriceInr) { this.currentPriceInr = currentPriceInr; }

    public BigDecimal getChange24hPct() { return change24hPct; }
    public void setChange24hPct(BigDecimal change24hPct) { this.change24hPct = change24hPct; }

    public BigDecimal getChange7dPct() { return change7dPct; }
    public void setChange7dPct(BigDecimal change7dPct) { this.change7dPct = change7dPct; }

    public BigDecimal getMarketCapInr() { return marketCapInr; }
    public void setMarketCapInr(BigDecimal marketCapInr) { this.marketCapInr = marketCapInr; }

    public BigDecimal getVolume24hInr() { return volume24hInr; }
    public void setVolume24hInr(BigDecimal volume24hInr) { this.volume24hInr = volume24hInr; }

    public BigDecimal getHigh24hInr() { return high24hInr; }
    public void setHigh24hInr(BigDecimal high24hInr) { this.high24hInr = high24hInr; }

    public BigDecimal getLow24hInr() { return low24hInr; }
    public void setLow24hInr(BigDecimal low24hInr) { this.low24hInr = low24hInr; }

    public Instant getFetchedAt() { return fetchedAt; }
    public void setFetchedAt(Instant fetchedAt) { this.fetchedAt = fetchedAt; }
}
