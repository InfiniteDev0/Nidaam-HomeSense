package com.nidaam.homesense.model.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("clickstream_events")
public class ClickstreamEvent {

    public enum Type { PAGE_VIEW, PRODUCT_VIEW, SEARCH, ADD_TO_CART, REMOVE_FROM_CART, WISHLIST_ADD, WISHLIST_REMOVE, PURCHASE, LOGIN }

    @Id
    private String id;
    private Long userId;
    private String sessionId;
    private Type eventType;
    private String productId;
    private String category;
    private String query;
    private String deviceType;
    private Instant ts;

    protected ClickstreamEvent() {
    }

    public ClickstreamEvent(Long userId, String sessionId, Type eventType, String productId, String category, String query, String deviceType) {
        this.userId = userId;
        this.sessionId = sessionId;
        this.eventType = eventType;
        this.productId = productId;
        this.category = category;
        this.query = query;
        this.deviceType = deviceType;
        this.ts = Instant.now();
    }

    public String getId() { return id; }
    public Long getUserId() { return userId; }
    public String getSessionId() { return sessionId; }
    public Type getEventType() { return eventType; }
    public String getProductId() { return productId; }
    public String getCategory() { return category; }
    public String getQuery() { return query; }
    public String getDeviceType() { return deviceType; }
    public Instant getTs() { return ts; }
}
