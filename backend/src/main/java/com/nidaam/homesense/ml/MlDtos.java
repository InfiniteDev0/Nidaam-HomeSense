package com.nidaam.homesense.ml;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** JSON contracts of the Python ML service. */
public final class MlDtos {

    private MlDtos() {
    }

    public record ChurnRequest(@JsonProperty("customer_ids") List<Long> customerIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChurnResponse(@JsonProperty("model_version") String modelVersion, List<Prediction> predictions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Prediction(@JsonProperty("customer_id") long customerId, double probability,
                             @JsonProperty("risk_level") String riskLevel,
                             @JsonProperty("days_inactive") int daysInactive,
                             @JsonProperty("top_factors") List<Factor> topFactors) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Factor(String label, double impact) {
    }

    public record RecommendationRequest(@JsonProperty("user_id") long userId, int k,
                                        @JsonProperty("exclude_product_ids") List<String> excludeProductIds,
                                        @JsonProperty("preferred_categories") List<String> preferredCategories) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecommendationResponse(@JsonProperty("model_version") String modelVersion, String source,
                                         @JsonProperty("latency_ms") double latencyMs, List<Item> items) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(@JsonProperty("product_id") String productId, double score,
                       @JsonProperty("because_product_id") String becauseProductId) {
    }

    public record SimilarRequest(@JsonProperty("product_id") String productId,
                                 @JsonProperty("recent_product_ids") List<String> recentProductIds,
                                 @JsonProperty("exclude_product_ids") List<String> excludeProductIds, int k) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SimilarResponse(@JsonProperty("model_version") String modelVersion,
                                  @JsonProperty("latency_ms") double latencyMs, List<Item> items) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RetrainStatus(String state, @JsonProperty("started_at") String startedAt,
                                @JsonProperty("finished_at") String finishedAt, String error) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Health(String status, @JsonProperty("models_loaded") boolean modelsLoaded,
                         @JsonProperty("uptime_seconds") long uptimeSeconds,
                         @JsonProperty("churn_model") String churnModel, String recommender) {
    }
}
