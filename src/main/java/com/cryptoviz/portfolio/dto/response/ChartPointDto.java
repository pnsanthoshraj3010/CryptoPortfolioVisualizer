package com.cryptoviz.portfolio.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record ChartPointDto(
        Instant timestamp,
        BigDecimal priceInr
) {}
