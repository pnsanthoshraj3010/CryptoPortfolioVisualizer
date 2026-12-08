package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.response.ChartPointDto;
import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.PriceCache;
import com.cryptoviz.portfolio.exception.ResourceNotFoundException;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.PriceCacheRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Service
public class CoinGeckoService {

    private static final Logger log = LoggerFactory.getLogger(CoinGeckoService.class);
    private static final List<String> PALETTE = List.of(
            "#3b82f6", "#0ea5e9", "#10b981", "#8b5cf6", "#f59e0b", "#ec4899", "#06b6d4"
    );

    private final RestClient restClient;
    private final CryptoAssetRepository assetRepository;
    private final PriceCacheRepository priceCacheRepository;
    private final long rateLimitCooldownSeconds;
    private final long refreshCooldownSeconds;

    private final AtomicReference<Instant> rateLimitedUntil = new AtomicReference<>(Instant.EPOCH);
    private final AtomicReference<Instant> lastManualRefreshAt = new AtomicReference<>(Instant.EPOCH);

    @Autowired
    public CoinGeckoService(
            RestClient coinGeckoRestClient,
            CryptoAssetRepository assetRepository,
            PriceCacheRepository priceCacheRepository,
            @Value("${app.coingecko.rate-limit-cooldown-seconds:60}") long rateLimitCooldownSeconds,
            @Value("${app.coingecko.refresh-cooldown-seconds:15}") long refreshCooldownSeconds) {
        this.restClient = coinGeckoRestClient;
        this.assetRepository = assetRepository;
        this.priceCacheRepository = priceCacheRepository;
        this.rateLimitCooldownSeconds = rateLimitCooldownSeconds;
        this.refreshCooldownSeconds = refreshCooldownSeconds;
    }

    public CoinGeckoService(
            RestClient coinGeckoRestClient,
            CryptoAssetRepository assetRepository,
            PriceCacheRepository priceCacheRepository) {
        this(coinGeckoRestClient, assetRepository, priceCacheRepository, 60L, 15L);
    }

    @Cacheable(value = "marketQuotes", key = "#query == null ? '' : #query.trim().toLowerCase()")
    public List<CoinQuoteDto> getMarketCoins(String query) {
        String trimmed = query == null ? "" : query.trim();
        List<CryptoAsset> assets = trimmed.isEmpty()
                ? assetRepository.findAllByOrderByRankAsc()
                : assetRepository.findByNameContainingIgnoreCaseOrSymbolContainingIgnoreCaseOrderByRankAsc(trimmed, trimmed);

        if (!trimmed.isEmpty() && assets.size() < 3 && !isCurrentlyRateLimited()) {
            discoverAndSaveAssetsFromCoinGecko(trimmed);
            assets = assetRepository.findByNameContainingIgnoreCaseOrSymbolContainingIgnoreCaseOrderByRankAsc(trimmed, trimmed);
        }

        if (assets.isEmpty()) {
            return List.of();
        }

        Map<String, CoinQuoteDto> quotesById = fetchQuotesForAssets(assets);
        return assets.stream()
                .map(a -> quotesById.getOrDefault(a.getCoinId(), emptyQuote(a, true, null)))
                .toList();
    }

    public Map<String, CoinQuoteDto> getQuotesByIds(Collection<String> coinIds) {
        if (coinIds == null || coinIds.isEmpty()) {
            return Map.of();
        }
        List<CryptoAsset> assets = assetRepository.findAllById(coinIds);
        return fetchQuotesForAssets(assets);
    }

    public CoinQuoteDto getCoinQuote(String coinId) {
        CryptoAsset asset = assetRepository.findById(coinId)
                .orElseThrow(() -> new ResourceNotFoundException("Cryptocurrency asset not found: " + coinId));
        return fetchQuotesForAssets(List.of(asset)).getOrDefault(coinId, emptyQuote(asset, true, null));
    }

    @Cacheable(value = "coinCharts", key = "#coinId + '_' + #days")
    public List<ChartPointDto> getCoinChart(String coinId, int days) {
        int clampedDays = Math.max(1, Math.min(days, 365));
        if (isCurrentlyRateLimited()) {
            return List.of();
        }
        try {
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/coins/{id}/market_chart")
                            .queryParam("vs_currency", "inr")
                            .queryParam("days", clampedDays)
                            .build(coinId))
                    .retrieve()
                    .body(JsonNode.class);

            if (root != null && root.has("prices") && root.get("prices").isArray()) {
                List<ChartPointDto> points = new ArrayList<>();
                for (JsonNode entry : root.get("prices")) {
                    if (entry.isArray() && entry.size() >= 2) {
                        Instant ts = Instant.ofEpochMilli(entry.get(0).asLong());
                        BigDecimal price = entry.get(1).decimalValue().setScale(2, RoundingMode.HALF_UP);
                        points.add(new ChartPointDto(ts, price));
                    }
                }
                return points;
            }
        } catch (RestClientResponseException ex) {
            handleHttpFailure("market_chart", ex);
        } catch (Exception ex) {
            log.warn("CoinGecko market_chart unavailable for {} ({}d): {}", coinId, clampedDays, ex.getMessage());
        }
        return List.of();
    }

    @CacheEvict(value = {"marketQuotes", "coinCharts"}, allEntries = true)
    public Map<String, Object> refreshMarketQuotes() {
        Instant now = Instant.now();
        Instant lastRefresh = lastManualRefreshAt.get();
        List<CryptoAsset> assets = assetRepository.findAllByOrderByRankAsc();
        if (now.isBefore(lastRefresh.plusSeconds(refreshCooldownSeconds))) {
            Map<String, CoinQuoteDto> cached = new LinkedHashMap<>();
            fillFromPriceCache(assets, cached);
            return buildRefreshMetadata(new ArrayList<>(cached.values()), true);
        }

        lastManualRefreshAt.set(now);
        Map<String, CoinQuoteDto> quotes = fetchQuotesForAssets(assets);
        return buildRefreshMetadata(new ArrayList<>(quotes.values()), false);
    }

    public boolean isCurrentlyRateLimited() {
        return Instant.now().isBefore(rateLimitedUntil.get());
    }

    private void discoverAndSaveAssetsFromCoinGecko(String query) {
        try {
            JsonNode searchRoot = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search")
                            .queryParam("query", query)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            if (searchRoot == null || !searchRoot.has("coins") || !searchRoot.get("coins").isArray()) {
                return;
            }

            List<CryptoAsset> newAssets = new ArrayList<>();
            int count = 0;
            for (JsonNode coinNode : searchRoot.get("coins")) {
                if (count >= 5) break;
                String id = coinNode.path("id").asText("").trim();
                String symbol = coinNode.path("symbol").asText("").trim().toUpperCase();
                String name = coinNode.path("name").asText("").trim();
                if (id.isEmpty() || symbol.isEmpty() || name.isEmpty() || assetRepository.existsById(id)) {
                    continue;
                }
                CryptoAsset asset = new CryptoAsset();
                asset.setCoinId(id);
                asset.setSymbol(symbol.length() > 20 ? symbol.substring(0, 20) : symbol);
                asset.setName(name.length() > 100 ? name.substring(0, 100) : name);
                asset.setRank(coinNode.path("market_cap_rank").isInt() ? coinNode.get("market_cap_rank").asInt() : 999);
                asset.setColor(PALETTE.get(Math.abs(id.hashCode()) % PALETTE.size()));
                asset.setImageUrl(coinNode.path("thumb").asText(null));
                newAssets.add(asset);
                count++;
            }

            if (!newAssets.isEmpty()) {
                assetRepository.saveAll(newAssets);
            }
        } catch (RestClientResponseException ex) {
            handleHttpFailure("search", ex);
        } catch (Exception ex) {
            log.warn("CoinGecko /search failed for '{}': {}", query, ex.getMessage());
        }
    }

    private Map<String, CoinQuoteDto> fetchQuotesForAssets(List<CryptoAsset> assets) {
        if (assets.isEmpty()) {
            return Map.of();
        }

        Map<String, CryptoAsset> assetMap = assets.stream()
                .collect(Collectors.toMap(CryptoAsset::getCoinId, a -> a, (a, b) -> a));

        Map<String, CoinQuoteDto> result = new LinkedHashMap<>();

        if (!isCurrentlyRateLimited()) {
            String idsParam = assets.stream()
                    .map(CryptoAsset::getCoinId)
                    .collect(Collectors.joining(","));

            try {
                JsonNode markets = restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/coins/markets")
                                .queryParam("vs_currency", "inr")
                                .queryParam("ids", idsParam)
                                .queryParam("sparkline", "true")
                                .queryParam("price_change_percentage", "24h,7d")
                                .build())
                        .retrieve()
                        .body(JsonNode.class);

                if (markets != null && markets.isArray()) {
                    Instant fetchedAt = Instant.now();
                    List<PriceCache> cachesToSave = new ArrayList<>();
                    for (JsonNode node : markets) {
                        String id = node.path("id").asText();
                        CryptoAsset asset = assetMap.get(id);
                        if (asset == null) continue;

                        BigDecimal currentPrice = decimalOrZero(node.get("current_price"));
                        BigDecimal change24h = decimalOrZero(node.get("price_change_percentage_24h"));
                        BigDecimal change7d = decimalOrZero(node.get("price_change_percentage_7d_in_currency"));
                        BigDecimal marketCap = decimalOrZero(node.get("market_cap"));
                        BigDecimal volume24h = decimalOrZero(node.get("total_volume"));
                        BigDecimal high24h = decimalOrZero(node.get("high_24h"));
                        BigDecimal low24h = decimalOrZero(node.get("low_24h"));

                        List<BigDecimal> sparkline = new ArrayList<>();
                        JsonNode sparkNode = node.path("sparkline_in_7d").path("price");
                        if (sparkNode.isArray()) {
                            for (JsonNode p : sparkNode) {
                                sparkline.add(p.decimalValue().setScale(2, RoundingMode.HALF_UP));
                            }
                        }

                        result.put(id, new CoinQuoteDto(
                                asset.getCoinId(),
                                asset.getSymbol(),
                                asset.getName(),
                                asset.getRank(),
                                asset.getColor(),
                                currentPrice,
                                change24h,
                                change7d,
                                marketCap,
                                volume24h,
                                high24h,
                                low24h,
                                sparkline,
                                false,
                                fetchedAt
                        ));

                        PriceCache cache = new PriceCache();
                        cache.setCoinId(id);
                        cache.setCurrentPriceInr(currentPrice);
                        cache.setChange24hPct(change24h);
                        cache.setChange7dPct(change7d);
                        cache.setMarketCapInr(marketCap);
                        cache.setVolume24hInr(volume24h);
                        cache.setHigh24hInr(high24h);
                        cache.setLow24hInr(low24h);
                        cache.setFetchedAt(fetchedAt);
                        cachesToSave.add(cache);
                    }
                    if (!cachesToSave.isEmpty()) {
                        priceCacheRepository.saveAll(cachesToSave);
                    }
                }
            } catch (RestClientResponseException ex) {
                handleHttpFailure("coins/markets", ex);
            } catch (Exception ex) {
                log.warn("CoinGecko /coins/markets unavailable, falling back to price_cache: {}", ex.getMessage());
            }
        } else {
            log.debug("CoinGecko cooldown active until {}; serving cached INR prices", rateLimitedUntil.get());
        }

        // Fill missing or rate-limited entries from PostgreSQL price_cache
        fillFromPriceCache(assets, result);

        return result;
    }

    private void fillFromPriceCache(List<CryptoAsset> assets, Map<String, CoinQuoteDto> result) {
        Map<String, CryptoAsset> assetMap = assets.stream()
                .collect(Collectors.toMap(CryptoAsset::getCoinId, a -> a, (a, b) -> a));

        List<String> missingIds = assets.stream()
                .map(CryptoAsset::getCoinId)
                .filter(id -> !result.containsKey(id))
                .toList();

        if (!missingIds.isEmpty()) {
            Map<String, PriceCache> cachedMap = priceCacheRepository.findAllById(missingIds).stream()
                    .collect(Collectors.toMap(PriceCache::getCoinId, c -> c));
            for (String id : missingIds) {
                CryptoAsset asset = assetMap.get(id);
                PriceCache cached = cachedMap.get(id);
                if (cached != null) {
                    result.put(id, new CoinQuoteDto(
                            asset.getCoinId(),
                            asset.getSymbol(),
                            asset.getName(),
                            asset.getRank(),
                            asset.getColor(),
                            cached.getCurrentPriceInr(),
                            cached.getChange24hPct(),
                            cached.getChange7dPct(),
                            cached.getMarketCapInr(),
                            cached.getVolume24hInr(),
                            cached.getHigh24hInr(),
                            cached.getLow24hInr(),
                            List.of(),
                            true,
                            cached.getFetchedAt()
                    ));
                } else {
                    result.put(id, emptyQuote(asset, true, null));
                }
            }
        }
    }

    private void handleHttpFailure(String endpoint, RestClientResponseException ex) {
        if (ex instanceof HttpClientErrorException.TooManyRequests || ex.getStatusCode().value() == 429) {
            long retrySeconds = rateLimitCooldownSeconds;
            String retryHeader = ex.getResponseHeaders() != null ? ex.getResponseHeaders().getFirst("Retry-After") : null;
            if (retryHeader != null) {
                try {
                    retrySeconds = Math.max(10L, Math.min(Long.parseLong(retryHeader.trim()), 300L));
                } catch (NumberFormatException ignored) {
                }
            }
            Instant until = Instant.now().plusSeconds(retrySeconds);
            rateLimitedUntil.set(until);
            log.warn("CoinGecko HTTP 429 rate limit hit on {}; cooling down until {}", endpoint, until);
        } else {
            log.warn("CoinGecko HTTP {} error on {}: {}", ex.getStatusCode().value(), endpoint, ex.getMessage());
        }
    }

    private Map<String, Object> buildRefreshMetadata(List<CoinQuoteDto> quotes, boolean throttled) {
        boolean anyStale = quotes.stream().anyMatch(CoinQuoteDto::stale);
        Instant latest = quotes.stream()
                .map(CoinQuoteDto::lastUpdated)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(Instant.now());

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("count", quotes.size());
        meta.put("stale", anyStale);
        meta.put("rateLimited", isCurrentlyRateLimited());
        meta.put("throttled", throttled);
        meta.put("refreshedAt", latest);
        return meta;
    }

    private BigDecimal decimalOrZero(JsonNode node) {
        if (node == null || node.isNull() || !node.isNumber()) {
            return BigDecimal.ZERO;
        }
        return node.decimalValue();
    }

    private CoinQuoteDto emptyQuote(CryptoAsset asset, boolean stale, Instant lastUpdated) {
        return new CoinQuoteDto(
                asset.getCoinId(),
                asset.getSymbol(),
                asset.getName(),
                asset.getRank(),
                asset.getColor(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(),
                stale,
                lastUpdated
        );
    }
}
