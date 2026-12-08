package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.dto.response.HoldingDto;
import com.cryptoviz.portfolio.dto.response.PortfolioSummaryDto;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.entity.TransactionType;
import com.cryptoviz.portfolio.exception.InsufficientHoldingsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WeightedAveragePnlCalculatorTest {

    private WeightedAveragePnlCalculator calculator;
    private CryptoAsset btc;
    private CryptoAsset eth;

    @BeforeEach
    void setUp() {
        calculator = new WeightedAveragePnlCalculator();

        btc = new CryptoAsset();
        btc.setCoinId("bitcoin");
        btc.setSymbol("BTC");
        btc.setName("Bitcoin");
        btc.setColor("#f7931a");

        eth = new CryptoAsset();
        eth.setCoinId("ethereum");
        eth.setSymbol("ETH");
        eth.setName("Ethereum");
        eth.setColor("#627eea");
    }

    @Test
    void multipleBuysWithFeesCalculateWeightedAverageCostBasis() {
        // Buy 1: 0.50 BTC @ ₹50,00,000 + ₹2,500 fee = ₹25,02,500
        // Buy 2: 0.50 BTC @ ₹60,00,000 + ₹3,000 fee = ₹30,03,000
        // Total: 1.00 BTC, total cost = ₹55,05,500, avg = ₹55,05,500.0000
        Transaction buy1 = tx(1L, btc, TransactionType.BUY, "0.50", "5000000", "2500", "2026-01-01T10:00:00Z");
        Transaction buy2 = tx(2L, btc, TransactionType.BUY, "0.50", "6000000", "3000", "2026-02-01T10:00:00Z");

        HoldingDto result = calculator.calculateHolding(
                btc,
                List.of(buy1, buy2),
                new BigDecimal("6000000"),
                new BigDecimal("2.50")
        );

        assertEquals(0, new BigDecimal("1.00000000").compareTo(result.heldQuantity()));
        assertEquals(0, new BigDecimal("5505500.0000").compareTo(result.avgBuyPriceInr()));
        assertEquals(0, new BigDecimal("5505500.00").compareTo(result.investedCostInr()));
        assertEquals(0, new BigDecimal("6000000.00").compareTo(result.currentValueInr()));
        assertEquals(0, new BigDecimal("494500.00").compareTo(result.unrealisedPnlInr()));
        assertEquals(0, new BigDecimal("8.98").compareTo(result.unrealisedPnlPct()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.realisedPnlInr()));
        assertEquals(0, new BigDecimal("5500.00").compareTo(result.totalFeesInr()));
    }

    @Test
    void partialSellCalculatesRealisedPnlUsingWeightedAverageCost() {
        // Buy 1: 1.00 BTC @ ₹50,00,000 (fee 0)
        // Buy 2: 1.00 BTC @ ₹70,00,000 (fee 0) -> WAC = ₹60,00,000 / BTC
        // Sell:  0.50 BTC @ ₹72,00,000 - ₹1,000 fee -> Net proceeds = ₹35,99,000
        // COGS = 0.50 * ₹60,00,000 = ₹30,00,000 -> Realised P/L = +₹5,99,000
        // Remaining: 1.50 BTC, cost basis = ₹90,00,000, avg = ₹60,00,000
        Transaction buy1 = tx(1L, btc, TransactionType.BUY, "1.0", "5000000", "0", "2026-01-01T10:00:00Z");
        Transaction buy2 = tx(2L, btc, TransactionType.BUY, "1.0", "7000000", "0", "2026-02-01T10:00:00Z");
        Transaction sell = tx(3L, btc, TransactionType.SELL, "0.5", "7200000", "1000", "2026-03-01T10:00:00Z");

        HoldingDto result = calculator.calculateHolding(
                btc,
                List.of(buy1, buy2, sell),
                new BigDecimal("7400000"),
                BigDecimal.ZERO
        );

        assertEquals(0, new BigDecimal("1.50000000").compareTo(result.heldQuantity()));
        assertEquals(0, new BigDecimal("6000000.0000").compareTo(result.avgBuyPriceInr()));
        assertEquals(0, new BigDecimal("9000000.00").compareTo(result.investedCostInr()));
        assertEquals(0, new BigDecimal("599000.00").compareTo(result.realisedPnlInr()));
        assertEquals(0, new BigDecimal("11100000.00").compareTo(result.currentValueInr()));
        assertEquals(0, new BigDecimal("2100000.00").compareTo(result.unrealisedPnlInr()));
    }

    @Test
    void buyAfterPartialSellReaveragesCostBasis() {
        // Buy 2 ETH @ ₹2,00,000 -> basis ₹4,00,000
        // Sell 1 ETH @ ₹2,50,000 -> COGS ₹2,00,000, Realised +₹50,000; remaining 1 ETH @ ₹2,00,000
        // Buy 1 ETH @ ₹3,00,000 -> remaining 2 ETH, basis ₹5,00,000 -> new WAC = ₹2,50,000
        Transaction buy1 = tx(1L, eth, TransactionType.BUY, "2", "200000", "0", "2026-01-01T10:00:00Z");
        Transaction sell = tx(2L, eth, TransactionType.SELL, "1", "250000", "0", "2026-02-01T10:00:00Z");
        Transaction buy2 = tx(3L, eth, TransactionType.BUY, "1", "300000", "0", "2026-03-01T10:00:00Z");

        HoldingDto result = calculator.calculateHolding(
                eth,
                List.of(buy1, sell, buy2),
                new BigDecimal("280000"),
                BigDecimal.ZERO
        );

        assertEquals(0, new BigDecimal("2.00000000").compareTo(result.heldQuantity()));
        assertEquals(0, new BigDecimal("250000.0000").compareTo(result.avgBuyPriceInr()));
        assertEquals(0, new BigDecimal("500000.00").compareTo(result.investedCostInr()));
        assertEquals(0, new BigDecimal("50000.00").compareTo(result.realisedPnlInr()));
        assertEquals(0, new BigDecimal("60000.00").compareTo(result.unrealisedPnlInr()));
    }

    @Test
    void fullExitClearsCostBasisWithoutRoundingResiduals() {
        Transaction buy1 = tx(1L, btc, TransactionType.BUY, "0.33333333", "5000000", "500", "2026-01-01T10:00:00Z");
        Transaction sellAll = tx(2L, btc, TransactionType.SELL, "0.33333333", "6000000", "500", "2026-02-01T10:00:00Z");

        HoldingDto result = calculator.calculateHolding(
                btc,
                List.of(buy1, sellAll),
                new BigDecimal("6500000"),
                BigDecimal.ZERO
        );

        assertEquals(0, BigDecimal.ZERO.compareTo(result.heldQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.investedCostInr()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.currentValueInr()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.unrealisedPnlInr()));
        assertTrue(result.realisedPnlInr().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void sellExceedingAvailableHoldingsThrowsException() {
        Transaction buy = tx(1L, btc, TransactionType.BUY, "0.50", "5000000", "0", "2026-01-01T10:00:00Z");
        Transaction oversell = tx(2L, btc, TransactionType.SELL, "0.50000001", "6000000", "0", "2026-02-01T10:00:00Z");

        assertThrows(InsufficientHoldingsException.class, () ->
                calculator.validateChronologicalLedger("BTC", List.of(buy, oversell)));
    }

    @Test
    void chronologicalValidationCatchesBackdatedSellBeforeBuy() {
        Transaction buyLater = tx(1L, btc, TransactionType.BUY, "1.0", "5000000", "0", "2026-03-01T10:00:00Z");
        Transaction sellEarlier = tx(2L, btc, TransactionType.SELL, "0.2", "5500000", "0", "2026-02-01T10:00:00Z");

        assertThrows(InsufficientHoldingsException.class, () ->
                calculator.validateChronologicalLedger("BTC", List.of(buyLater, sellEarlier)));
    }

    @Test
    void portfolioSummaryAggregatesHoldingsAndOverallReturn() {
        HoldingDto btcHolding = new HoldingDto(
                "bitcoin", "BTC", "Bitcoin", "#f7931a",
                new BigDecimal("1.00000000"), new BigDecimal("5000000.0000"),
                new BigDecimal("6000000.0000"), new BigDecimal("2.00"),
                new BigDecimal("5000000.00"), new BigDecimal("6000000.00"),
                new BigDecimal("1000000.00"), new BigDecimal("20.00"),
                new BigDecimal("150000.00"), new BigDecimal("1000.00"),
                new BigDecimal("1.20000000"), new BigDecimal("0.20000000")
        );
        HoldingDto ethHolding = new HoldingDto(
                "ethereum", "ETH", "Ethereum", "#627eea",
                new BigDecimal("2.00000000"), new BigDecimal("250000.0000"),
                new BigDecimal("200000.0000"), new BigDecimal("-5.00"),
                new BigDecimal("500000.00"), new BigDecimal("400000.00"),
                new BigDecimal("-100000.00"), new BigDecimal("-20.00"),
                BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("2.00000000"), BigDecimal.ZERO
        );

        PortfolioSummaryDto summary = calculator.calculatePortfolioSummary(
                List.of(btcHolding, ethHolding),
                Map.<String, CoinQuoteDto>of()
        );

        assertEquals(0, new BigDecimal("5500000.00").compareTo(summary.investedAmountInr()));
        assertEquals(0, new BigDecimal("6400000.00").compareTo(summary.currentValueInr()));
        assertEquals(0, new BigDecimal("900000.00").compareTo(summary.unrealisedPnlInr()));
        assertEquals(0, new BigDecimal("150000.00").compareTo(summary.realisedPnlInr()));
        assertEquals(0, new BigDecimal("1050000.00").compareTo(summary.netPnlInr()));
        // 900,000 / 5,500,000 = 16.36%
        assertEquals(0, new BigDecimal("16.36").compareTo(summary.returnPct()));
    }

    @Test
    void unavailableZeroMarketPricePreservesHeldQuantityAndInvestedBasis() {
        Transaction buy = tx(1L, btc, TransactionType.BUY, "0.25", "6000000", "1000", "2026-01-01T10:00:00Z");

        HoldingDto result = calculator.calculateHolding(btc, List.of(buy), BigDecimal.ZERO, null);

        assertEquals(0, new BigDecimal("0.25000000").compareTo(result.heldQuantity()));
        assertEquals(0, new BigDecimal("1501000.00").compareTo(result.investedCostInr()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.currentValueInr()));
    }

    private Transaction tx(
            Long id,
            CryptoAsset asset,
            TransactionType type,
            String qty,
            String price,
            String fee,
            String executedAt) {
        Transaction t = new Transaction();
        t.setId(id);
        t.setAsset(asset);
        t.setTxType(type);
        t.setQuantity(new BigDecimal(qty));
        t.setPricePerUnitInr(new BigDecimal(price));
        t.setFeeInr(new BigDecimal(fee));
        t.setExecutedAt(Instant.parse(executedAt));
        return t;
    }
}
