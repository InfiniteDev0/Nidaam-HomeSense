package com.nidaam.homesense.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** Running purchase totals for one customer. */
@Entity
@Table(name = "customer_metrics")
public class CustomerMetrics {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "total_orders")
    private int totalOrders;

    @Column(name = "total_spent")
    private BigDecimal totalSpent = BigDecimal.ZERO;

    @Column(name = "avg_order_value")
    private BigDecimal avgOrderValue = BigDecimal.ZERO;

    @Column(name = "offers_redeemed")
    private int offersRedeemed;

    @Column(name = "first_order_at")
    private Instant firstOrderAt;

    @Column(name = "last_order_at")
    private Instant lastOrderAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected CustomerMetrics() {
    }

    public CustomerMetrics(Long userId) {
        this.userId = userId;
        this.updatedAt = Instant.now();
    }

    /** Applies one placed order to the totals. */
    public void recordOrder(BigDecimal orderTotal, boolean offerRedeemed, Instant placedAt) {
        totalOrders++;
        totalSpent = totalSpent.add(orderTotal);
        avgOrderValue = totalSpent.divide(BigDecimal.valueOf(totalOrders), 2, RoundingMode.HALF_UP);
        if (offerRedeemed) {
            offersRedeemed++;
        }
        if (firstOrderAt == null) {
            firstOrderAt = placedAt;
        }
        lastOrderAt = placedAt;
        updatedAt = placedAt;
    }

    public Long getUserId() { return userId; }
    public int getTotalOrders() { return totalOrders; }
    public BigDecimal getTotalSpent() { return totalSpent; }
    public BigDecimal getAvgOrderValue() { return avgOrderValue; }
    public int getOffersRedeemed() { return offersRedeemed; }
    public Instant getFirstOrderAt() { return firstOrderAt; }
    public Instant getLastOrderAt() { return lastOrderAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
