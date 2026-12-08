package com.cryptoviz.portfolio.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CoinQuoteDto(
        String coinId,
        String symbol,
        String name,
        Integer rank,
        String color,
        BigDecimal currentPriceInr,
        BigDecimal change24hPct,
        BigDecimal change7dPct,
        BigDecimal marketCapInr,
        BigDecimal volume24hInr,
        BigDecimal high24hInr,
        BigDecimal low24hInr,
        List<BigDecimal> sparkline7d,
        boolean stale,
        Instant lastUpdated
) {}
