package com.cryptoviz.portfolio.repository;

import com.cryptoviz.portfolio.entity.CryptoAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CryptoAssetRepository extends JpaRepository<CryptoAsset, String> {

    List<CryptoAsset> findAllByOrderByRankAsc();

    List<CryptoAsset> findByNameContainingIgnoreCaseOrSymbolContainingIgnoreCaseOrderByRankAsc(String name, String symbol);
}
