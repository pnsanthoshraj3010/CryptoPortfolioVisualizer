package com.cryptoviz.portfolio.dto.response;

import java.math.BigDecimal;

public record HoldingDto(
        String coinId,
        String symbol,
        String name,
        String color,
        BigDecimal heldQuantity,
        BigDecimal avgBuyPriceInr,
        BigDecimal currentPriceInr,
        BigDecimal change24hPct,
        BigDecimal investedCostInr,
        BigDecimal currentValueInr,
        BigDecimal unrealisedPnlInr,
        BigDecimal unrealisedPnlPct,
        BigDecimal realisedPnlInr,
        BigDecimal totalFeesInr,
        BigDecimal totalBoughtQty,
        BigDecimal totalSoldQty
) {}
