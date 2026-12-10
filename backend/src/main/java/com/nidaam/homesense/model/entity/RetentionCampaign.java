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

@Entity
@Table(name = "retention_campaigns")
public class RetentionCampaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(name = "target_risk")
    private String targetRisk;

    @Column(name = "discount_percent")
    private int discountPercent;

    private String message;

    @Column(name = "valid_days")
    private int validDays;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "trigger_type")
    private Enums.CampaignTrigger triggerType;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "recipients_count")
    private int recipientsCount;

    @Column(name = "created_at")
    private Instant createdAt;

    protected RetentionCampaign() {
    }

    public RetentionCampaign(String name, String targetRisk, int discountPercent, String message, int validDays,
                             Enums.CampaignTrigger triggerType, Long createdBy) {
        this.name = name;
        this.targetRisk = targetRisk;
        this.discountPercent = discountPercent;
        this.message = message;
        this.validDays = validDays;
        this.triggerType = triggerType;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getTargetRisk() { return targetRisk; }
    public int getDiscountPercent() { return discountPercent; }
    public String getMessage() { return message; }
    public int getValidDays() { return validDays; }
    public Enums.CampaignTrigger getTriggerType() { return triggerType; }
    public Long getCreatedBy() { return createdBy; }
    public int getRecipientsCount() { return recipientsCount; }
    public void setRecipientsCount(int count) { this.recipientsCount = count; }
    public Instant getCreatedAt() { return createdAt; }
}
