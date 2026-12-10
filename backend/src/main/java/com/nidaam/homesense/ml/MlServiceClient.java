package com.nidaam.homesense.ml;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/** REST bridge to the Python microservice. Callers decide how to handle failures. */
@Component
public class MlServiceClient {

    private final RestTemplate fast;
    private final RestTemplate batch;

    public MlServiceClient(@Qualifier("mlFastRestTemplate") RestTemplate fast, @Qualifier("mlBatchRestTemplate") RestTemplate batch) {
        this.fast = fast;
        this.batch = batch;
    }

    public MlDtos.RecommendationResponse recommendations(MlDtos.RecommendationRequest request) {
        return fast.postForObject("/get-recommendations", request, MlDtos.RecommendationResponse.class);
    }

    public MlDtos.SimilarResponse similarItems(MlDtos.SimilarRequest request) {
        return fast.postForObject("/similar-items", request, MlDtos.SimilarResponse.class);
    }

    public MlDtos.Health health() {
        return fast.getForObject("/health", MlDtos.Health.class);
    }

    public MlDtos.ChurnResponse predictChurn(MlDtos.ChurnRequest request) {
        return batch.postForObject("/predict-churn", request, MlDtos.ChurnResponse.class);
    }

    public JsonNode modelMetrics() {
        return batch.getForObject("/model-metrics", JsonNode.class);
    }

    public MlDtos.RetrainStatus startRetrain() {
        return batch.postForObject("/retrain", null, MlDtos.RetrainStatus.class);
    }

    public MlDtos.RetrainStatus retrainStatus() {
        return batch.getForObject("/retrain/status", MlDtos.RetrainStatus.class);
    }
}
