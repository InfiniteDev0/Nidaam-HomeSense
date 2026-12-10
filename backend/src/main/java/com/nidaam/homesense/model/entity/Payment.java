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

import java.math.BigDecimal;
import java.time.Instant;

/** The money side of an order. Simulated: it records what happened, never card or wallet details. */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id")
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Enums.PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Enums.PaymentStatus status;

    private BigDecimal amount;

    private String reference;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Payment() {
    }

    public Payment(Long orderId, Enums.PaymentMethod method, BigDecimal amount, String reference, Instant at) {
        this.orderId = orderId;
        this.method = method;
        this.amount = amount;
        this.reference = reference;
        // Cash is collected by the driver; card and mobile money are taken when the order is placed.
        this.status = method == Enums.PaymentMethod.CASH_ON_DELIVERY ? Enums.PaymentStatus.PENDING : Enums.PaymentStatus.PAID;
        this.createdAt = at;
        this.updatedAt = at;
    }

    public void markDelivered(Instant at) {
        if (status == Enums.PaymentStatus.PENDING) {
            status = Enums.PaymentStatus.PAID;
            updatedAt = at;
        }
    }

    public void markCancelled(Instant at) {
        status = status == Enums.PaymentStatus.PAID ? Enums.PaymentStatus.REFUNDED : Enums.PaymentStatus.VOIDED;
        updatedAt = at;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Enums.PaymentMethod getMethod() { return method; }
    public Enums.PaymentStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getReference() { return reference; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
