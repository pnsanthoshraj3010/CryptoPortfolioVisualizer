package com.cryptoviz.portfolio.dto.response;

import com.cryptoviz.portfolio.entity.AlertCondition;

import java.math.BigDecimal;
import java.util.List;

public record WatchlistItemResponse(
        String coinId,
        String symbol,
        String name,
        String color,
        Integer rank,
        BigDecimal currentPriceInr,
        BigDecimal change24hPct,
        BigDecimal change7dPct,
        List<BigDecimal> sparkline7d,
        BigDecimal targetPriceInr,
        AlertCondition alertCondition
) {}
