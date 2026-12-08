package com.cryptoviz.portfolio.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PortfolioHistoryPointDto(
        LocalDate date,
        BigDecimal valueInr,
        BigDecimal investedInr
) {}
