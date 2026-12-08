package com.cryptoviz.portfolio.dto.response;

public record UserResponse(
        Long id,
        String username,
        String displayName,
        String email,
        String defaultCurrency
) {}
