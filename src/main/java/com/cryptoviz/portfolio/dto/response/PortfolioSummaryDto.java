package com.cryptoviz.portfolio.dto.response;

import java.math.BigDecimal;

public record PortfolioSummaryDto(
        BigDecimal totalBalanceInr,
        BigDecimal investedAmountInr,
        BigDecimal currentValueInr,
        BigDecimal unrealisedPnlInr,
        BigDecimal realisedPnlInr,
        BigDecimal netPnlInr,
        BigDecimal returnPct,
        BigDecimal change24hInr,
        BigDecimal change24hPct
) {}
