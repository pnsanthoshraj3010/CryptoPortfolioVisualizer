package com.cryptoviz.portfolio.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "coin_id", nullable = false)
    private CryptoAsset asset;

    @Enumerated(EnumType.STRING)
    @Column(name = "tx_type", nullable = false, length = 10)
    private TransactionType txType;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal quantity;

    @Column(name = "price_per_unit_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal pricePerUnitInr;

    @Column(name = "fee_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal feeInr = BigDecimal.ZERO;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    @Column(length = 255)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.feeInr == null) {
            this.feeInr = BigDecimal.ZERO;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public CryptoAsset getAsset() { return asset; }
    public void setAsset(CryptoAsset asset) { this.asset = asset; }

    public TransactionType getTxType() { return txType; }
    public void setTxType(TransactionType txType) { this.txType = txType; }

    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }

    public BigDecimal getPricePerUnitInr() { return pricePerUnitInr; }
    public void setPricePerUnitInr(BigDecimal pricePerUnitInr) { this.pricePerUnitInr = pricePerUnitInr; }

    public BigDecimal getFeeInr() { return feeInr; }
    public void setFeeInr(BigDecimal feeInr) { this.feeInr = feeInr; }

    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
