package com.cryptoviz.portfolio.controller;

import com.cryptoviz.portfolio.dto.response.AssetAnalyticsResponse;
import com.cryptoviz.portfolio.dto.response.HoldingDto;
import com.cryptoviz.portfolio.dto.response.PortfolioHistoryPointDto;
import com.cryptoviz.portfolio.dto.response.PortfolioSummaryResponse;
import com.cryptoviz.portfolio.service.PortfolioService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/portfolio")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping("/summary")
    public ResponseEntity<PortfolioSummaryResponse> getSummary() {
        return ResponseEntity.ok(portfolioService.getPortfolioSummary());
    }

    @GetMapping("/holdings")
    public ResponseEntity<List<HoldingDto>> getHoldings() {
        return ResponseEntity.ok(portfolioService.getPortfolioSummary().holdings());
    }

    @GetMapping("/holdings/{coinId}")
    public ResponseEntity<AssetAnalyticsResponse> getAssetAnalytics(
            @PathVariable String coinId,
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(portfolioService.getAssetAnalytics(coinId, days));
    }

    @GetMapping("/pnl/history")
    public ResponseEntity<List<PortfolioHistoryPointDto>> getPortfolioHistory(
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(portfolioService.getPortfolioHistory(days));
    }
}
