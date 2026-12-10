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

/** One batch churn-scoring pass over the customer base. */
@Entity
@Table(name = "scoring_runs")
public class ScoringRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_version")
    private String modelVersion;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "triggered_by")
    private Enums.RunTrigger triggeredBy;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Enums.RunStatus status = Enums.RunStatus.RUNNING;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "customers_scored")
    private int customersScored;

    @Column(name = "high_count")
    private int highCount;

    @Column(name = "medium_count")
    private int mediumCount;

    @Column(name = "low_count")
    private int lowCount;

    @Column(name = "offers_created")
    private int offersCreated;

    @Column(name = "error_message")
    private String errorMessage;

    protected ScoringRun() {
    }

    public ScoringRun(Enums.RunTrigger triggeredBy) {
        this.triggeredBy = triggeredBy;
        this.startedAt = Instant.now();
    }

    public void complete(String version, int high, int medium, int low) {
        this.modelVersion = version;
        this.highCount = high;
        this.mediumCount = medium;
        this.lowCount = low;
        this.customersScored = high + medium + low;
        this.status = Enums.RunStatus.COMPLETED;
        this.finishedAt = Instant.now();
    }

    public void fail(String message) {
        this.status = Enums.RunStatus.FAILED;
        this.errorMessage = message == null ? "Unknown error" : message.substring(0, Math.min(message.length(), 500));
        this.finishedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getModelVersion() { return modelVersion; }
    public Enums.RunTrigger getTriggeredBy() { return triggeredBy; }
    public Enums.RunStatus getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public int getCustomersScored() { return customersScored; }
    public int getHighCount() { return highCount; }
    public int getMediumCount() { return mediumCount; }
    public int getLowCount() { return lowCount; }
    public int getOffersCreated() { return offersCreated; }
    public void setOffersCreated(int offersCreated) { this.offersCreated = offersCreated; }
    public String getErrorMessage() { return errorMessage; }
}
