package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.dto.response.HoldingDto;
import com.cryptoviz.portfolio.dto.response.PortfolioSummaryDto;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.entity.TransactionType;
import com.cryptoviz.portfolio.exception.InsufficientHoldingsException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Pure BigDecimal Weighted-Average Cost Basis (WAC) P/L engine.
 * Zero floating-point arithmetic is used in any calculation.
 */
@Service
public class WeightedAveragePnlCalculator {

    private static final int CALC_SCALE = 12;
    private static final int INR_DISPLAY_SCALE = 2;
    private static final int PRICE_DISPLAY_SCALE = 4;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    /**
     * Validates that at every chronological point, cumulative SELL quantity
     * never exceeds currently held quantity for the coin.
     */
    public void validateChronologicalLedger(String symbol, List<Transaction> coinTransactions) {
        List<Transaction> sorted = sortChronologically(coinTransactions);
        BigDecimal held = BigDecimal.ZERO;

        for (Transaction tx : sorted) {
            if (tx.getTxType() == TransactionType.BUY) {
                held = held.add(tx.getQuantity());
            } else if (tx.getTxType() == TransactionType.SELL) {
                if (tx.getQuantity().compareTo(held) > 0) {
                    throw new InsufficientHoldingsException(
                            String.format("Insufficient %s holdings at %s: attempted to sell %s, available %s",
                                    symbol,
                                    tx.getExecutedAt(),
                                    tx.getQuantity().stripTrailingZeros().toPlainString(),
                                    held.stripTrailingZeros().toPlainString())
                    );
                }
                held = held.subtract(tx.getQuantity());
            }
        }
    }

    /**
     * Computes Weighted-Average Cost Basis, Realised P/L, and Unrealised P/L for one asset.
     */
    public HoldingDto calculateHolding(
            CryptoAsset asset,
            List<Transaction> coinTransactions,
            BigDecimal currentPriceInr,
            BigDecimal change24hPct) {

        List<Transaction> sorted = sortChronologically(coinTransactions);

        BigDecimal heldQty = BigDecimal.ZERO;
        BigDecimal totalCostBasis = BigDecimal.ZERO;
        BigDecimal realisedPnl = BigDecimal.ZERO;
        BigDecimal totalFees = BigDecimal.ZERO;
        BigDecimal totalBought = BigDecimal.ZERO;
        BigDecimal totalSold = BigDecimal.ZERO;

        for (Transaction tx : sorted) {
            BigDecimal qty = tx.getQuantity();
            BigDecimal unitPrice = tx.getPricePerUnitInr();
            BigDecimal fee = tx.getFeeInr() != null ? tx.getFeeInr() : BigDecimal.ZERO;
            totalFees = totalFees.add(fee);

            if (tx.getTxType() == TransactionType.BUY) {
                BigDecimal purchaseCost = qty.multiply(unitPrice).add(fee);
                heldQty = heldQty.add(qty);
                totalCostBasis = totalCostBasis.add(purchaseCost);
                totalBought = totalBought.add(qty);
            } else if (tx.getTxType() == TransactionType.SELL) {
                if (qty.compareTo(heldQty) > 0) {
                    throw new InsufficientHoldingsException(
                            String.format("Insufficient %s holdings to sell %s (available: %s)",
                                    asset.getSymbol(),
                                    qty.stripTrailingZeros().toPlainString(),
                                    heldQty.stripTrailingZeros().toPlainString())
                    );
                }

                BigDecimal avgUnitCost = totalCostBasis.divide(heldQty, CALC_SCALE, RoundingMode.HALF_UP);
                BigDecimal costOfSold;
                if (qty.compareTo(heldQty) == 0) {
                    // Full exit: consume exact remaining cost basis to avoid rounding residuals
                    costOfSold = totalCostBasis;
                    heldQty = BigDecimal.ZERO;
                    totalCostBasis = BigDecimal.ZERO;
                } else {
                    costOfSold = avgUnitCost.multiply(qty)
                            .setScale(PRICE_DISPLAY_SCALE, RoundingMode.HALF_UP)
                            .min(totalCostBasis);
                    heldQty = heldQty.subtract(qty);
                    totalCostBasis = totalCostBasis.subtract(costOfSold);
                }

                BigDecimal netProceeds = qty.multiply(unitPrice).subtract(fee);
                BigDecimal tradeRealisedPnl = netProceeds.subtract(costOfSold);
                realisedPnl = realisedPnl.add(tradeRealisedPnl);
                totalSold = totalSold.add(qty);
            }
        }

        BigDecimal safePrice = currentPriceInr != null ? currentPriceInr : BigDecimal.ZERO;
        BigDecimal safeChange24h = change24hPct != null ? change24hPct : BigDecimal.ZERO;

        BigDecimal avgBuyPrice = heldQty.compareTo(BigDecimal.ZERO) > 0
                ? totalCostBasis.divide(heldQty, PRICE_DISPLAY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(PRICE_DISPLAY_SCALE, RoundingMode.HALF_UP);

        BigDecimal investedCost = totalCostBasis.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);
        BigDecimal currentValue = heldQty.multiply(safePrice).setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);
        BigDecimal unrealisedPnl = currentValue.subtract(investedCost);

        BigDecimal unrealisedPnlPct = investedCost.compareTo(BigDecimal.ZERO) > 0
                ? unrealisedPnl.multiply(HUNDRED).divide(investedCost, INR_DISPLAY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);

        return new HoldingDto(
                asset.getCoinId(),
                asset.getSymbol(),
                asset.getName(),
                asset.getColor(),
                heldQty.setScale(8, RoundingMode.HALF_UP),
                avgBuyPrice,
                safePrice.setScale(PRICE_DISPLAY_SCALE, RoundingMode.HALF_UP),
                safeChange24h.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                investedCost,
                currentValue,
                unrealisedPnl,
                unrealisedPnlPct,
                realisedPnl.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalFees.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalBought.setScale(8, RoundingMode.HALF_UP),
                totalSold.setScale(8, RoundingMode.HALF_UP)
        );
    }

    /**
     * Aggregates holding metrics into portfolio-wide KPI totals.
     */
    public PortfolioSummaryDto calculatePortfolioSummary(
            List<HoldingDto> holdings,
            Map<String, CoinQuoteDto> quotesByCoinId) {

        BigDecimal totalInvested = BigDecimal.ZERO;
        BigDecimal totalCurrentValue = BigDecimal.ZERO;
        BigDecimal totalRealised = BigDecimal.ZERO;
        BigDecimal total24hDelta = BigDecimal.ZERO;

        for (HoldingDto h : holdings) {
            totalInvested = totalInvested.add(h.investedCostInr());
            totalCurrentValue = totalCurrentValue.add(h.currentValueInr());
            totalRealised = totalRealised.add(h.realisedPnlInr());

            if (h.heldQuantity().compareTo(BigDecimal.ZERO) > 0) {
                CoinQuoteDto quote = quotesByCoinId.get(h.coinId());
                BigDecimal pct24h = quote != null && quote.change24hPct() != null
                        ? quote.change24hPct()
                        : h.change24hPct();

                BigDecimal divisor = BigDecimal.ONE.add(pct24h.divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP));
                if (divisor.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal prevPrice = h.currentPriceInr().divide(divisor, CALC_SCALE, RoundingMode.HALF_UP);
                    BigDecimal deltaPerUnit = h.currentPriceInr().subtract(prevPrice);
                    total24hDelta = total24hDelta.add(h.heldQuantity().multiply(deltaPerUnit));
                }
            }
        }

        BigDecimal totalUnrealised = totalCurrentValue.subtract(totalInvested);
        BigDecimal totalNetPnl = totalUnrealised.add(totalRealised);

        BigDecimal returnPct = totalInvested.compareTo(BigDecimal.ZERO) > 0
                ? totalUnrealised.multiply(HUNDRED).divide(totalInvested, INR_DISPLAY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);

        BigDecimal scaled24hDelta = total24hDelta.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);
        BigDecimal prevTotalValue = totalCurrentValue.subtract(scaled24hDelta);
        BigDecimal change24hPct = prevTotalValue.compareTo(BigDecimal.ZERO) > 0
                ? scaled24hDelta.multiply(HUNDRED).divide(prevTotalValue, INR_DISPLAY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP);

        return new PortfolioSummaryDto(
                totalCurrentValue.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalInvested.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalCurrentValue.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalUnrealised.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalRealised.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalNetPnl.setScale(INR_DISPLAY_SCALE, RoundingMode.HALF_UP),
                returnPct,
                scaled24hDelta,
                change24hPct
        );
    }

    private List<Transaction> sortChronologically(List<Transaction> transactions) {
        return transactions.stream()
                .sorted(Comparator.comparing(Transaction::getExecutedAt)
                        .thenComparing(t -> t.getId() != null ? t.getId() : Long.MAX_VALUE))
                .toList();
    }
}
