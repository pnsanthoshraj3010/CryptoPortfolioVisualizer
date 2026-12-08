package com.cryptoviz.portfolio.repository;

import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.entity.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByUserIdOrderByExecutedAtAscIdAsc(Long userId);

    List<Transaction> findByUserIdOrderByExecutedAtDescIdDesc(Long userId);

    List<Transaction> findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(Long userId, String coinId);

    List<Transaction> findByUserIdAndTxTypeOrderByExecutedAtDescIdDesc(Long userId, TransactionType txType);

    Optional<Transaction> findByIdAndUserId(Long id, Long userId);
}
