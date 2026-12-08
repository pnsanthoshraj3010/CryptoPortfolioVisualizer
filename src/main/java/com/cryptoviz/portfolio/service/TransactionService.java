package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.request.TransactionRequest;
import com.cryptoviz.portfolio.dto.response.TransactionResponse;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.entity.Transaction;
import com.cryptoviz.portfolio.entity.TransactionType;
import com.cryptoviz.portfolio.entity.User;
import com.cryptoviz.portfolio.exception.ResourceNotFoundException;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.TransactionRepository;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final CryptoAssetRepository assetRepository;
    private final WeightedAveragePnlCalculator pnlCalculator;

    public TransactionService(
            TransactionRepository transactionRepository,
            UserRepository userRepository,
            CryptoAssetRepository assetRepository,
            WeightedAveragePnlCalculator pnlCalculator) {
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.assetRepository = assetRepository;
        this.pnlCalculator = pnlCalculator;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> getUserTransactions(String coinId, TransactionType txType, String search) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Transaction> all = transactionRepository.findByUserIdOrderByExecutedAtDescIdDesc(userId);

        String normalizedSearch = search != null ? search.trim().toLowerCase() : "";

        return all.stream()
                .filter(tx -> coinId == null || coinId.isBlank() || tx.getAsset().getCoinId().equals(coinId))
                .filter(tx -> txType == null || tx.getTxType() == txType)
                .filter(tx -> normalizedSearch.isEmpty()
                        || tx.getAsset().getName().toLowerCase().contains(normalizedSearch)
                        || tx.getAsset().getSymbol().toLowerCase().contains(normalizedSearch)
                        || (tx.getNotes() != null && tx.getNotes().toLowerCase().contains(normalizedSearch)))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public TransactionResponse createTransaction(TransactionRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
        CryptoAsset asset = assetRepository.findById(request.coinId())
                .orElseThrow(() -> new ResourceNotFoundException("Cryptocurrency asset not found: " + request.coinId()));

        Transaction candidate = new Transaction();
        candidate.setUser(user);
        candidate.setAsset(asset);
        candidate.setTxType(request.txType());
        candidate.setQuantity(request.quantity());
        candidate.setPricePerUnitInr(request.pricePerUnitInr());
        candidate.setFeeInr(request.feeInr() != null ? request.feeInr() : BigDecimal.ZERO);
        candidate.setExecutedAt(request.executedAt());
        candidate.setNotes(request.notes());

        List<Transaction> coinTimeline = new ArrayList<>(
                transactionRepository.findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, asset.getCoinId())
        );
        coinTimeline.add(candidate);
        pnlCalculator.validateChronologicalLedger(asset.getSymbol(), coinTimeline);

        Transaction saved = transactionRepository.save(candidate);
        return toResponse(saved);
    }

    @Transactional
    public TransactionResponse updateTransaction(Long transactionId, TransactionRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        Transaction existing = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));

        String previousCoinId = existing.getAsset().getCoinId();
        String previousSymbol = existing.getAsset().getSymbol();

        CryptoAsset targetAsset = assetRepository.findById(request.coinId())
                .orElseThrow(() -> new ResourceNotFoundException("Cryptocurrency asset not found: " + request.coinId()));

        existing.setAsset(targetAsset);
        existing.setTxType(request.txType());
        existing.setQuantity(request.quantity());
        existing.setPricePerUnitInr(request.pricePerUnitInr());
        existing.setFeeInr(request.feeInr() != null ? request.feeInr() : BigDecimal.ZERO);
        existing.setExecutedAt(request.executedAt());
        existing.setNotes(request.notes());

        if (!previousCoinId.equals(targetAsset.getCoinId())) {
            List<Transaction> oldCoinRemaining = transactionRepository
                    .findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, previousCoinId)
                    .stream()
                    .filter(t -> !t.getId().equals(transactionId))
                    .toList();
            pnlCalculator.validateChronologicalLedger(previousSymbol, oldCoinRemaining);

            List<Transaction> newCoinTimeline = new ArrayList<>(
                    transactionRepository.findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, targetAsset.getCoinId())
            );
            newCoinTimeline.add(existing);
            pnlCalculator.validateChronologicalLedger(targetAsset.getSymbol(), newCoinTimeline);
        } else {
            List<Transaction> coinTimeline = transactionRepository
                    .findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, targetAsset.getCoinId());
            pnlCalculator.validateChronologicalLedger(targetAsset.getSymbol(), coinTimeline);
        }

        Transaction saved = transactionRepository.save(existing);
        return toResponse(saved);
    }

    @Transactional
    public void deleteTransaction(Long transactionId) {
        Long userId = SecurityUtils.getCurrentUserId();
        Transaction existing = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));

        List<Transaction> remainingForCoin = transactionRepository
                .findByUserIdAndAssetCoinIdOrderByExecutedAtAscIdAsc(userId, existing.getAsset().getCoinId())
                .stream()
                .filter(t -> !t.getId().equals(transactionId))
                .toList();

        pnlCalculator.validateChronologicalLedger(existing.getAsset().getSymbol(), remainingForCoin);
        transactionRepository.delete(existing);
    }

    public TransactionResponse toResponse(Transaction tx) {
        BigDecimal total = tx.getQuantity()
                .multiply(tx.getPricePerUnitInr())
                .setScale(2, RoundingMode.HALF_UP);
        return new TransactionResponse(
                tx.getId(),
                tx.getAsset().getCoinId(),
                tx.getAsset().getSymbol(),
                tx.getAsset().getName(),
                tx.getAsset().getColor(),
                tx.getTxType(),
                tx.getQuantity(),
                tx.getPricePerUnitInr(),
                tx.getFeeInr(),
                total,
                tx.getExecutedAt(),
                tx.getNotes()
        );
    }
}
