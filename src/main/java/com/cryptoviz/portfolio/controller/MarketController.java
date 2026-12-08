package com.cryptoviz.portfolio.controller;

import com.cryptoviz.portfolio.dto.response.ChartPointDto;
import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.service.CoinGeckoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final CoinGeckoService coinGeckoService;

    public MarketController(CoinGeckoService coinGeckoService) {
        this.coinGeckoService = coinGeckoService;
    }

    @GetMapping("/coins")
    public ResponseEntity<List<CoinQuoteDto>> getCoins(@RequestParam(required = false) String query) {
        return ResponseEntity.ok(coinGeckoService.getMarketCoins(query));
    }

    @GetMapping("/prices")
    public ResponseEntity<Map<String, CoinQuoteDto>> getPrices(@RequestParam String ids) {
        List<String> coinIds = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return ResponseEntity.ok(coinGeckoService.getQuotesByIds(coinIds));
    }

    @GetMapping("/coins/{coinId}/chart")
    public ResponseEntity<List<ChartPointDto>> getCoinChart(
            @PathVariable String coinId,
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(coinGeckoService.getCoinChart(coinId, days));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refreshMarketPrices() {
        return ResponseEntity.ok(coinGeckoService.refreshMarketQuotes());
    }
}
