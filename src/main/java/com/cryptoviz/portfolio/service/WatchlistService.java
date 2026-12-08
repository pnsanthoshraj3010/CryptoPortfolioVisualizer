package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.request.WatchlistAlertRequest;
import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.dto.response.WatchlistItemResponse;
import com.cryptoviz.portfolio.entity.AlertCondition;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.User;
import com.cryptoviz.portfolio.entity.WatchlistItem;
import com.cryptoviz.portfolio.exception.ResourceNotFoundException;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.repository.WatchlistRepository;
import com.cryptoviz.portfolio.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final UserRepository userRepository;
    private final CryptoAssetRepository assetRepository;
    private final CoinGeckoService coinGeckoService;

    public WatchlistService(
            WatchlistRepository watchlistRepository,
            UserRepository userRepository,
            CryptoAssetRepository assetRepository,
            CoinGeckoService coinGeckoService) {
        this.watchlistRepository = watchlistRepository;
        this.userRepository = userRepository;
        this.assetRepository = assetRepository;
        this.coinGeckoService = coinGeckoService;
    }

    @Transactional(readOnly = true)
    public List<WatchlistItemResponse> getUserWatchlist() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<WatchlistItem> items = watchlistRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (items.isEmpty()) {
            return List.of();
        }

        List<String> coinIds = items.stream().map(i -> i.getAsset().getCoinId()).toList();
        Map<String, CoinQuoteDto> quotes = coinGeckoService.getQuotesByIds(coinIds);

        return items.stream().map(item -> {
            CryptoAsset asset = item.getAsset();
            CoinQuoteDto q = quotes.get(asset.getCoinId());
            return new WatchlistItemResponse(
                    asset.getCoinId(),
                    asset.getSymbol(),
                    asset.getName(),
                    asset.getColor(),
                    asset.getRank(),
                    q != null ? q.currentPriceInr() : BigDecimal.ZERO,
                    q != null ? q.change24hPct() : BigDecimal.ZERO,
                    q != null ? q.change7dPct() : BigDecimal.ZERO,
                    q != null ? q.sparkline7d() : List.of(),
                    item.getTargetPriceInr(),
                    item.getAlertCondition()
            );
        }).toList();
    }

    @Transactional
    public Map<String, Object> toggleWatchlist(String coinId) {
        Long userId = SecurityUtils.getCurrentUserId();
        Optional<WatchlistItem> existing = watchlistRepository.findByUserIdAndAssetCoinId(userId, coinId);
        if (existing.isPresent()) {
            watchlistRepository.delete(existing.get());
            return Map.of("coinId", coinId, "starred", false);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        CryptoAsset asset = assetRepository.findById(coinId)
                .orElseThrow(() -> new ResourceNotFoundException("Cryptocurrency asset not found: " + coinId));

        CoinQuoteDto quote = coinGeckoService.getCoinQuote(coinId);
        BigDecimal defaultTarget = quote.currentPriceInr()
                .multiply(new BigDecimal("1.10"))
                .setScale(2, RoundingMode.HALF_UP);

        WatchlistItem item = new WatchlistItem();
        item.setUser(user);
        item.setAsset(asset);
        item.setTargetPriceInr(defaultTarget);
        item.setAlertCondition(AlertCondition.ABOVE);
        watchlistRepository.save(item);

        return Map.of("coinId", coinId, "starred", true);
    }

    @Transactional
    public WatchlistItemResponse updateAlert(String coinId, WatchlistAlertRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        WatchlistItem item = watchlistRepository.findByUserIdAndAssetCoinId(userId, coinId)
                .orElseThrow(() -> new ResourceNotFoundException("Coin is not in your watchlist: " + coinId));

        item.setTargetPriceInr(request.targetPriceInr());
        item.setAlertCondition(request.alertCondition());
        WatchlistItem saved = watchlistRepository.save(item);

        CoinQuoteDto q = coinGeckoService.getCoinQuote(coinId);
        return new WatchlistItemResponse(
                saved.getAsset().getCoinId(),
                saved.getAsset().getSymbol(),
                saved.getAsset().getName(),
                saved.getAsset().getColor(),
                saved.getAsset().getRank(),
                q.currentPriceInr(),
                q.change24hPct(),
                q.change7dPct(),
                q.sparkline7d(),
                saved.getTargetPriceInr(),
                saved.getAlertCondition()
        );
    }

    @Transactional
    public void removeFromWatchlist(String coinId) {
        Long userId = SecurityUtils.getCurrentUserId();
        WatchlistItem item = watchlistRepository.findByUserIdAndAssetCoinId(userId, coinId)
                .orElseThrow(() -> new ResourceNotFoundException("Coin is not in your watchlist: " + coinId));
        watchlistRepository.delete(item);
    }
}
