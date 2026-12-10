package com.nidaam.homesense.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;

@Entity
@Table(name = "wishlist_items")
@IdClass(WishlistItem.Key.class)
public class WishlistItem {

    public record Key(Long userId, String productId) implements Serializable {
        public Key() {
            this(null, null);
        }
    }

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Column(name = "product_id")
    private String productId;

    @Column(name = "added_at")
    private Instant addedAt;

    protected WishlistItem() {
    }

    public WishlistItem(Long userId, String productId) {
        this.userId = userId;
        this.productId = productId;
        this.addedAt = Instant.now();
    }

    public Long getUserId() { return userId; }
    public String getProductId() { return productId; }
    public Instant getAddedAt() { return addedAt; }
}
