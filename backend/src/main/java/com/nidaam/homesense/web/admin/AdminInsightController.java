package com.nidaam.homesense.web.admin;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.service.DashboardService;
import com.nidaam.homesense.service.ModelHealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** Business dashboard and the health of the two models. */
@RestController
@RequestMapping("/api/admin")
public class AdminInsightController {

    private final DashboardService dashboard;
    private final ModelHealthService models;

    public AdminInsightController(DashboardService dashboard, ModelHealthService models) {
        this.dashboard = dashboard;
        this.models = models;
    }

    @GetMapping("/dashboard")
    public Views.DashboardStats dashboard() {
        return dashboard.stats();
    }

    @GetMapping("/models")
    public Api.ModelScreen models() {
        return new Api.ModelScreen(models.status(), models.metrics());
    }

    @PostMapping("/models/retrain")
    public ResponseEntity<MlDtos.RetrainStatus> retrain() {
        try {
            return ResponseEntity.accepted().body(models.startRetrain());
        } catch (HttpClientErrorException.Conflict e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MlDtos.RetrainStatus("running", null, null, "A retraining job is already running"));
        } catch (RestClientException e) {
            return unreachable();
        }
    }

    @GetMapping("/models/retrain")
    public ResponseEntity<MlDtos.RetrainStatus> retrainStatus() {
        try {
            return ResponseEntity.ok(models.retrainStatus());
        } catch (RestClientException e) {
            return unreachable();
        }
    }

    private static ResponseEntity<MlDtos.RetrainStatus> unreachable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new MlDtos.RetrainStatus("failed", null, null, "The ML service could not be reached"));
    }
}
