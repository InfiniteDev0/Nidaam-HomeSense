package com.nidaam.homesense.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** A personal discount alert sent to one customer by a retention campaign. */
@Entity
@Table(name = "promo_offers")
public class PromoOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String code;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "discount_percent")
    private int discountPercent;

    private String message;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Enums.OfferStatus status = Enums.OfferStatus.ACTIVE;

    @Column(name = "is_read")
    private boolean read;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "redeemed_at")
    private Instant redeemedAt;

    @Column(name = "order_id")
    private Long orderId;

    protected PromoOffer() {
    }

    public PromoOffer(String code, Long userId, Long campaignId, int discountPercent, String message, Instant expiresAt) {
        this.code = code;
        this.userId = userId;
        this.campaignId = campaignId;
        this.discountPercent = discountPercent;
        this.message = message;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(Instant at) {
        return status == Enums.OfferStatus.ACTIVE && expiresAt.isAfter(at);
    }

    public void redeem(Long orderId, Instant at) {
        this.status = Enums.OfferStatus.REDEEMED;
        this.orderId = orderId;
        this.redeemedAt = at;
    }

    /** Gives the code back when the order it paid for is cancelled. */
    public void restore() {
        this.status = Enums.OfferStatus.ACTIVE;
        this.orderId = null;
        this.redeemedAt = null;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public Long getUserId() { return userId; }
    public Long getCampaignId() { return campaignId; }
    public int getDiscountPercent() { return discountPercent; }
    public String getMessage() { return message; }
    public Enums.OfferStatus getStatus() { return status; }
    public void setStatus(Enums.OfferStatus status) { this.status = status; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRedeemedAt() { return redeemedAt; }
    public Long getOrderId() { return orderId; }
}
