package com.cryptoviz.portfolio.controller;

import com.cryptoviz.portfolio.dto.request.WatchlistAlertRequest;
import com.cryptoviz.portfolio.dto.response.WatchlistItemResponse;
import com.cryptoviz.portfolio.service.WatchlistService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/watchlist")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @GetMapping
    public ResponseEntity<List<WatchlistItemResponse>> getWatchlist() {
        return ResponseEntity.ok(watchlistService.getUserWatchlist());
    }

    @PostMapping("/{coinId}")
    public ResponseEntity<Map<String, Object>> toggleWatchlist(@PathVariable String coinId) {
        return ResponseEntity.ok(watchlistService.toggleWatchlist(coinId));
    }

    @PutMapping("/{coinId}/alert")
    public ResponseEntity<WatchlistItemResponse> updateAlert(
            @PathVariable String coinId,
            @Valid @RequestBody WatchlistAlertRequest request) {
        return ResponseEntity.ok(watchlistService.updateAlert(coinId, request));
    }

    @DeleteMapping("/{coinId}")
    public ResponseEntity<Void> removeWatchlist(@PathVariable String coinId) {
        watchlistService.removeFromWatchlist(coinId);
        return ResponseEntity.noContent().build();
    }
}
