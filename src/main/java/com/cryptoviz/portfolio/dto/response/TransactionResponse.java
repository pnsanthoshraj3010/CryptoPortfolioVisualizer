package com.cryptoviz.portfolio.dto.response;

import com.cryptoviz.portfolio.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
        Long id,
        String coinId,
        String symbol,
        String coinName,
        String color,
        TransactionType txType,
        BigDecimal quantity,
        BigDecimal pricePerUnitInr,
        BigDecimal feeInr,
        BigDecimal totalInr,
        Instant executedAt,
        String notes
) {}
