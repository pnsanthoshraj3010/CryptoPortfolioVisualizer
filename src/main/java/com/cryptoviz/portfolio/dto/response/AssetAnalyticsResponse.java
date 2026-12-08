package com.cryptoviz.portfolio.dto.response;

import java.util.List;

public record AssetAnalyticsResponse(
        CoinQuoteDto coin,
        HoldingDto holding,
        List<ChartPointDto> chartPoints,
        List<TransactionResponse> transactions
) {}
