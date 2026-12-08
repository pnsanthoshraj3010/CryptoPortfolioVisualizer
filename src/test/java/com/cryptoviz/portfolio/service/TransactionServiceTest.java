package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.request.TransactionRequest;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.entity.TransactionType;
import com.cryptoviz.portfolio.entity.User;
import com.cryptoviz.portfolio.exception.InsufficientHoldingsException;
import com.cryptoviz.portfolio.exception.ResourceNotFoundException;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.TransactionRepository;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CryptoAssetRepository assetRepository;

    private TransactionService transactionService;
    private User user;
    private CryptoAsset btc;

    @BeforeEach
    void setUp() {
        transactionService = new TransactionService(
                transactionRepository,
                userRepository,
                assetRepository,
                new WeightedAveragePnlCalculator()
        );

        user = new User();
        user.setId(42L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setPasswordHash("hashed");
        user.setDefaultCurrency("INR");

        btc = new CryptoAsset();
        btc.setCoinId("bitcoin");
        btc.setSymbol("BTC");
        btc.setName("Bitcoin");

        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createSellExceedingHoldingsIsRejectedAndNotSaved() {
        Transaction existingBuy = new Transaction();
        existingBuy.setId(1L);
        existingBuy.setUser(user);
        existingBuy.setAsset(btc);
        existingBuy.setTxType(TransactionType.BUY);
        existingBuy.setQuantity(new BigDecimal("0.25"));
        existingBuy.setPricePerUnitInr(new BigDecimal("6000000"));
        existingBuy.setFeeInr(BigDecimal.ZERO);
        existingBuy.setExecutedAt(Instant.parse("2026-01-10T10:00:00Z"));

        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(assetRepository.findById("bitcoin")).thenReturn(Optional.of(btc));
        when(transactionRepository.findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(42L, "bitcoin"))
                .thenReturn(List.of(existingBuy));

        TransactionRequest oversellRequest = new TransactionRequest(
                "bitcoin",
                TransactionType.SELL,
                new BigDecimal("0.40"),
                new BigDecimal("7000000"),
                BigDecimal.ZERO,
                Instant.parse("2026-02-10T10:00:00Z"),
                "Invalid sell"
        );

        assertThrows(InsufficientHoldingsException.class, () ->
                transactionService.createTransaction(oversellRequest));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void updateTransactionEnforcesUserOwnership() {
        when(transactionRepository.findByIdAndUserId(999L, 42L)).thenReturn(Optional.empty());

        TransactionRequest req = new TransactionRequest(
                "bitcoin",
                TransactionType.BUY,
                new BigDecimal("0.10"),
                new BigDecimal("6000000"),
                BigDecimal.ZERO,
                Instant.now(),
                null
        );

        assertThrows(ResourceNotFoundException.class, () ->
                transactionService.updateTransaction(999L, req));
    }

    @Test
    void deletingBuyThatLeavesLaterSellUncoveredIsRejected() {
        Transaction buy = new Transaction();
        buy.setId(10L);
        buy.setUser(user);
        buy.setAsset(btc);
        buy.setTxType(TransactionType.BUY);
        buy.setQuantity(new BigDecimal("1.0"));
        buy.setPricePerUnitInr(new BigDecimal("5000000"));
        buy.setFeeInr(BigDecimal.ZERO);
        buy.setExecutedAt(Instant.parse("2026-01-01T10:00:00Z"));

        Transaction sell = new Transaction();
        sell.setId(11L);
        sell.setUser(user);
        sell.setAsset(btc);
        sell.setTxType(TransactionType.SELL);
        sell.setQuantity(new BigDecimal("0.5"));
        sell.setPricePerUnitInr(new BigDecimal("6000000"));
        sell.setFeeInr(BigDecimal.ZERO);
        sell.setExecutedAt(Instant.parse("2026-02-01T10:00:00Z"));

        when(transactionRepository.findByIdAndUserId(10L, 42L)).thenReturn(Optional.of(buy));
        when(transactionRepository.findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(42L, "bitcoin"))
                .thenReturn(List.of(buy, sell));

        assertThrows(InsufficientHoldingsException.class, () ->
                transactionService.deleteTransaction(10L));
        verify(transactionRepository, never()).delete(any());
    }
}
