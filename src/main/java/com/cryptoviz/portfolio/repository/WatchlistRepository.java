package com.cryptoviz.portfolio.repository;

import com.cryptoviz.portfolio.entity.WatchlistItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WatchlistRepository extends JpaRepository<WatchlistItem, Long> {

    List<WatchlistItem> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<WatchlistItem> findByUserIdAndAssetCoinId(Long userId, String coinId);

    boolean existsByUserIdAndAssetCoinId(Long userId, String coinId);
}
