package com.cryptoviz.portfolio.dto.request;

import com.cryptoviz.portfolio.entity.AlertCondition;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record WatchlistAlertRequest(
        @NotNull(message = "Target price is required")
        @DecimalMin(value = "0.0000", message = "Target price cannot be negative")
        BigDecimal targetPriceInr,

        @NotNull(message = "Alert condition is required")
        AlertCondition alertCondition
) {}
