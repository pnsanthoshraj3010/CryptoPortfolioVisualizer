package com.cryptoviz.portfolio.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "assets")
public class CryptoAsset {

    @Id
    @Column(name = "coin_id", length = 100)
    private String coinId;

    @Column(nullable = false, length = 20)
    private String symbol;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "market_cap_rank")
    private Integer rank;

    @Column(nullable = false, length = 20)
    private String color = "#3b82f6";

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl;

    public String getCoinId() { return coinId; }
    public void setCoinId(String coinId) { this.coinId = coinId; }

    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}
