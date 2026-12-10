package com.nidaam.homesense.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.ml.MlServiceClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.concurrent.atomic.AtomicReference;

/** Reads model evaluation results and live status from the ML service. */
@Service
public class ModelHealthService {

    public record ServiceStatus(boolean reachable, boolean modelsLoaded, long uptimeSeconds, long latencyMillis, String churnModel, String recommender) {
    }

    private final MlServiceClient ml;
    private final AtomicReference<JsonNode> lastKnownMetrics = new AtomicReference<>();

    public ModelHealthService(MlServiceClient ml) {
        this.ml = ml;
    }

    public ServiceStatus status() {
        long started = System.nanoTime();
        try {
            MlDtos.Health health = ml.health();
            long latency = (System.nanoTime() - started) / 1_000_000;
            return new ServiceStatus(true, health.modelsLoaded(), health.uptimeSeconds(), latency, health.churnModel(), health.recommender());
        } catch (RestClientException e) {
            return new ServiceStatus(false, false, 0, 0, null, null);
        }
    }

    /** Latest metrics, or the last ones retrieved if the service is down. Null if never retrieved. */
    public JsonNode metrics() {
        try {
            JsonNode metrics = ml.modelMetrics();
            lastKnownMetrics.set(metrics);
            return metrics;
        } catch (RestClientException e) {
            return lastKnownMetrics.get();
        }
    }

    public MlDtos.RetrainStatus startRetrain() {
        return ml.startRetrain();
    }

    public MlDtos.RetrainStatus retrainStatus() {
        return ml.retrainStatus();
    }
}
