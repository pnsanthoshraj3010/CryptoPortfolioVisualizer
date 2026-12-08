package com.cryptoviz.portfolio.dto.request;

import com.cryptoviz.portfolio.entity.TransactionType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionRequest(
        @NotBlank(message = "Coin ID is required")
        @Size(max = 100)
        String coinId,

        @NotNull(message = "Transaction type (BUY or SELL) is required")
        TransactionType txType,

        @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0.00000001", message = "Quantity must be greater than zero")
        @Digits(integer = 11, fraction = 8, message = "Quantity supports up to 8 decimal places")
        BigDecimal quantity,

        @NotNull(message = "Price per unit in INR is required")
        @DecimalMin(value = "0.0000", message = "Price cannot be negative")
        @Digits(integer = 15, fraction = 4)
        BigDecimal pricePerUnitInr,

        @DecimalMin(value = "0.0000", message = "Fee cannot be negative")
        @Digits(integer = 15, fraction = 4)
        BigDecimal feeInr,

        @NotNull(message = "Execution timestamp is required")
        Instant executedAt,

        @Size(max = 255, message = "Notes must be at most 255 characters")
        String notes
) {}
