package com.cryptoviz.portfolio.dto.response;

import java.time.Instant;
import java.util.List;

public record PortfolioSummaryResponse(
        String currency,
        boolean stalePrices,
        Instant lastUpdated,
        PortfolioSummaryDto summary,
        List<HoldingDto> holdings
) {}
