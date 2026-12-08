package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.response.*;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.repository.TransactionRepository;
import com.cryptoviz.portfolio.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class PortfolioService {

    private final TransactionRepository transactionRepository;
    private final CoinGeckoService coinGeckoService;
    private final WeightedAveragePnlCalculator pnlCalculator;
    private final TransactionService transactionService;

    public PortfolioService(
            TransactionRepository transactionRepository,
            CoinGeckoService coinGeckoService,
            WeightedAveragePnlCalculator pnlCalculator,
            TransactionService transactionService) {
        this.transactionRepository = transactionRepository;
        this.coinGeckoService = coinGeckoService;
        this.pnlCalculator = pnlCalculator;
        this.transactionService = transactionService;
    }

    @Transactional(readOnly = true)
    public PortfolioSummaryResponse getPortfolioSummary() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Transaction> allTransactions = transactionRepository.findByUserIdOrderByExecutedAtAscIdAsc(userId);

        if (allTransactions.isEmpty()) {
            PortfolioSummaryDto emptySummary = new PortfolioSummaryDto(
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            );
            return new PortfolioSummaryResponse("INR", false, Instant.now(), emptySummary, List.of());
        }

        Map<String, List<Transaction>> byCoin = new LinkedHashMap<>();
        Map<String, CryptoAsset> assetsById = new LinkedHashMap<>();
        for (Transaction tx : allTransactions) {
            String coinId = tx.getAsset().getCoinId();
            assetsById.putIfAbsent(coinId, tx.getAsset());
            byCoin.computeIfAbsent(coinId, k -> new ArrayList<>()).add(tx);
        }

        Map<String, CoinQuoteDto> quotes = coinGeckoService.getQuotesByIds(byCoin.keySet());
        boolean anyStale = quotes.values().stream().anyMatch(CoinQuoteDto::stale);
        Instant latestQuoteTime = quotes.values().stream()
                .map(CoinQuoteDto::lastUpdated)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(Instant.now());

        List<HoldingDto> holdings = new ArrayList<>();
        for (Map.Entry<String, List<Transaction>> entry : byCoin.entrySet()) {
            String coinId = entry.getKey();
            CoinQuoteDto quote = quotes.get(coinId);
            BigDecimal price = quote != null ? quote.currentPriceInr() : BigDecimal.ZERO;
            BigDecimal change24h = quote != null ? quote.change24hPct() : BigDecimal.ZERO;

            holdings.add(pnlCalculator.calculateHolding(
                    assetsById.get(coinId),
                    entry.getValue(),
                    price,
                    change24h
            ));
        }

        holdings.sort(Comparator.comparing(HoldingDto::currentValueInr).reversed());
        PortfolioSummaryDto summary = pnlCalculator.calculatePortfolioSummary(holdings, quotes);

        return new PortfolioSummaryResponse("INR", anyStale, latestQuoteTime, summary, holdings);
    }

    @Transactional(readOnly = true)
    public AssetAnalyticsResponse getAssetAnalytics(String coinId, int days) {
        Long userId = SecurityUtils.getCurrentUserId();
        CoinQuoteDto quote = coinGeckoService.getCoinQuote(coinId);
        List<Transaction> coinTxs = transactionRepository
                .findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, coinId);

        HoldingDto holding = null;
        if (!coinTxs.isEmpty()) {
            holding = pnlCalculator.calculateHolding(
                    coinTxs.get(0).getAsset(),
                    coinTxs,
                    quote.currentPriceInr(),
                    quote.change24hPct()
            );
        }

        List<ChartPointDto> chartPoints = coinGeckoService.getCoinChart(coinId, days);
        List<TransactionResponse> txResponses = coinTxs.stream()
                .sorted(Comparator.comparing(Transaction::getExecutedAt).reversed())
                .map(transactionService::toResponse)
                .toList();

        return new AssetAnalyticsResponse(quote, holding, chartPoints, txResponses);
    }

    @Transactional(readOnly = true)
    public List<PortfolioHistoryPointDto> getPortfolioHistory(int days) {
        int clampedDays = Math.max(7, Math.min(days, 365));
        Long userId = SecurityUtils.getCurrentUserId();
        List<Transaction> allTransactions = transactionRepository.findByUserIdOrderByExecutedAtAscIdAsc(userId);
        PortfolioSummaryResponse current = getPortfolioSummary();

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<PortfolioHistoryPointDto> history = new ArrayList<>();

        // Build daily cumulative invested cost basis and current mark-to-market anchor
        for (int offset = clampedDays - 1; offset >= 0; offset--) {
            LocalDate day = today.minusDays(offset);
            Instant endOfDay = day.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);

            BigDecimal cumulativeInvested = BigDecimal.ZERO;
            Map<String, List<Transaction>> upToDay = new LinkedHashMap<>();
            Map<String, CryptoAsset> assets = new LinkedHashMap<>();

            for (Transaction tx : allTransactions) {
                if (!tx.getExecutedAt().isAfter(endOfDay)) {
                    String coinId = tx.getAsset().getCoinId();
                    assets.putIfAbsent(coinId, tx.getAsset());
                    upToDay.computeIfAbsent(coinId, k -> new ArrayList<>()).add(tx);
                }
            }

            BigDecimal estimatedValue = BigDecimal.ZERO;
            Map<String, CoinQuoteDto> quotes = current.holdings().stream()
                    .collect(java.util.stream.Collectors.toMap(
                            HoldingDto::coinId,
                            h -> new CoinQuoteDto(h.coinId(), h.symbol(), h.name(), 0, h.color(),
                                    h.currentPriceInr(), h.change24hPct(), BigDecimal.ZERO,
                                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                                    List.of(), false, Instant.now()),
                            (a, b) -> a
                    ));

            for (Map.Entry<String, List<Transaction>> e : upToDay.entrySet()) {
                CoinQuoteDto q = quotes.get(e.getKey());
                BigDecimal price = q != null ? q.currentPriceInr() : BigDecimal.ZERO;
                HoldingDto h = pnlCalculator.calculateHolding(assets.get(e.getKey()), e.getValue(), price, BigDecimal.ZERO);
                cumulativeInvested = cumulativeInvested.add(h.investedCostInr());
                estimatedValue = estimatedValue.add(h.currentValueInr());
            }

            history.add(new PortfolioHistoryPointDto(
                    day,
                    estimatedValue.setScale(2, RoundingMode.HALF_UP),
                    cumulativeInvested.setScale(2, RoundingMode.HALF_UP)
            ));
        }

        return history;
    }
}
