package com.cryptoviz.portfolio.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
    name = "watchlist_items",
    uniqueConstraints = @UniqueConstraint(name = "uk_watchlist_user_coin", columnNames = {"user_id", "coin_id"})
)
public class WatchlistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "coin_id", nullable = false)
    private CryptoAsset asset;

    @Column(name = "target_price_inr", nullable = false, precision = 19, scale = 4)
    private BigDecimal targetPriceInr = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_condition", nullable = false, length = 10)
    private AlertCondition alertCondition = AlertCondition.ABOVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.targetPriceInr == null) {
            this.targetPriceInr = BigDecimal.ZERO;
        }
        if (this.alertCondition == null) {
            this.alertCondition = AlertCondition.ABOVE;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public CryptoAsset getAsset() { return asset; }
    public void setAsset(CryptoAsset asset) { this.asset = asset; }

    public BigDecimal getTargetPriceInr() { return targetPriceInr; }
    public void setTargetPriceInr(BigDecimal targetPriceInr) { this.targetPriceInr = targetPriceInr; }

    public AlertCondition getAlertCondition() { return alertCondition; }
    public void setAlertCondition(AlertCondition alertCondition) { this.alertCondition = alertCondition; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
