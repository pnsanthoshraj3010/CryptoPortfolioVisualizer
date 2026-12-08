package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.PriceCache;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.PriceCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@ExtendWith(MockitoExtension.class)
class CoinGeckoServiceTest {

    @Mock
    private CryptoAssetRepository assetRepository;
    @Mock
    private PriceCacheRepository priceCacheRepository;

    private MockRestServiceServer mockServer;
    private CoinGeckoService coinGeckoService;
    private CryptoAsset btc;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.coingecko.com/api/v3");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        coinGeckoService = new CoinGeckoService(builder.build(), assetRepository, priceCacheRepository, 60L, 15L);

        btc = new CryptoAsset();
        btc.setCoinId("bitcoin");
        btc.setSymbol("BTC");
        btc.setName("Bitcoin");
        btc.setRank(1);
        btc.setColor("#f7931a");
    }

    @Test
    void fetchesInrPricesAndPersistsPriceCache() {
        when(assetRepository.findAllByOrderByRankAsc()).thenReturn(List.of(btc));

        String json = """
                [
                  {
                    "id": "bitcoin",
                    "current_price": 7850000,
                    "market_cap": 155200000000000,
                    "total_volume": 3420000000000,
                    "high_24h": 7920000,
                    "low_24h": 7610000,
                    "price_change_percentage_24h": 2.84,
                    "price_change_percentage_7d_in_currency": 6.12,
                    "sparkline_in_7d": { "price": [7400000, 7600000, 7850000] }
                  }
                ]
                """;

        mockServer.expect(requestTo(containsString("/coins/markets?vs_currency=inr")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<CoinQuoteDto> quotes = coinGeckoService.getMarketCoins("");

        assertEquals(1, quotes.size());
        CoinQuoteDto quote = quotes.get(0);
        assertEquals(0, new BigDecimal("7850000").compareTo(quote.currentPriceInr()));
        assertEquals(0, new BigDecimal("155200000000000").compareTo(quote.marketCapInr()));
        assertEquals(0, new BigDecimal("2.84").compareTo(quote.change24hPct()));
        assertFalse(quote.stale());
        assertNotNull(quote.lastUpdated());
        verify(priceCacheRepository, times(1)).saveAll(anyList());
        mockServer.verify();
    }

    @Test
    void handlesHttp429RateLimitWithCooldownAndPriceCacheFallback() {
        when(assetRepository.findAllById(List.of("bitcoin"))).thenReturn(List.of(btc));

        PriceCache cached = new PriceCache();
        cached.setCoinId("bitcoin");
        cached.setCurrentPriceInr(new BigDecimal("7700000.0000"));
        cached.setChange24hPct(new BigDecimal("1.5000"));
        cached.setMarketCapInr(new BigDecimal("150000000000000.00"));
        cached.setFetchedAt(Instant.parse("2026-12-07T12:00:00Z"));
        when(priceCacheRepository.findAllById(List.of("bitcoin"))).thenReturn(List.of(cached));

        HttpHeaders headers = new HttpHeaders();
        headers.add("Retry-After", "45");
        mockServer.expect(requestTo(containsString("/coins/markets")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(headers));

        var firstResult = coinGeckoService.getQuotesByIds(List.of("bitcoin"));
        assertTrue(coinGeckoService.isCurrentlyRateLimited());
        assertTrue(firstResult.get("bitcoin").stale());
        assertEquals(0, new BigDecimal("7700000.0000").compareTo(firstResult.get("bitcoin").currentPriceInr()));
        assertEquals(Instant.parse("2026-12-07T12:00:00Z"), firstResult.get("bitcoin").lastUpdated());

        // Second call during cooldown skips external HTTP call and serves cache directly
        var secondResult = coinGeckoService.getQuotesByIds(List.of("bitcoin"));
        assertTrue(secondResult.get("bitcoin").stale());
        mockServer.verify();
    }

    @Test
    void fallsBackToPriceCacheOnTimeoutWithoutThrowing() {
        when(assetRepository.findAllById(List.of("bitcoin"))).thenReturn(List.of(btc));
        when(priceCacheRepository.findAllById(List.of("bitcoin"))).thenReturn(List.of());

        mockServer.expect(requestTo(containsString("/coins/markets")))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out");
                });

        var result = coinGeckoService.getQuotesByIds(List.of("bitcoin"));
        assertTrue(result.containsKey("bitcoin"));
        assertTrue(result.get("bitcoin").stale());
        assertEquals(0, BigDecimal.ZERO.compareTo(result.get("bitcoin").currentPriceInr()));
    }
}
