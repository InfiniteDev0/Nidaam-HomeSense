package com.nidaam.homesense.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "churn_predictions")
public class ChurnPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id")
    private Long runId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    private BigDecimal probability;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "risk_level")
    private Enums.RiskLevel riskLevel;

    @Column(name = "days_inactive")
    private int daysInactive;

    @Column(name = "top_factors", columnDefinition = "text")
    private String topFactors;

    @Column(name = "scored_at")
    private Instant scoredAt;

    public Long getId() { return id; }
    public Long getRunId() { return runId; }
    public User getUser() { return user; }
    public BigDecimal getProbability() { return probability; }
    public Enums.RiskLevel getRiskLevel() { return riskLevel; }
    public int getDaysInactive() { return daysInactive; }
    public String getTopFactors() { return topFactors; }
    public Instant getScoredAt() { return scoredAt; }
}
