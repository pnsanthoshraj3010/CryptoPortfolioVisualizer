package com.cryptoviz.portfolio.repository;

import com.cryptoviz.portfolio.entity.PriceCache;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceCacheRepository extends JpaRepository<PriceCache, String> {
}
