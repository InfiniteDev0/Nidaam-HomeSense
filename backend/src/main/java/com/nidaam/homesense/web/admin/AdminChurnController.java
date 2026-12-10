package com.nidaam.homesense.web.admin;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.ChurnQueryService;
import com.nidaam.homesense.service.ChurnScoringService;
import com.nidaam.homesense.service.RetentionService;
import com.nidaam.homesense.web.ApiProblem;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Churn monitoring and the retention offers that follow from it. */
@RestController
@RequestMapping("/api/admin/churn")
public class AdminChurnController {

    private final ChurnQueryService queries;
    private final ChurnScoringService scoring;
    private final RetentionService retention;
    private final Validator validator;

    public AdminChurnController(ChurnQueryService queries, ChurnScoringService scoring, RetentionService retention, Validator validator) {
        this.queries = queries;
        this.scoring = scoring;
        this.retention = retention;
        this.validator = validator;
    }

    @GetMapping
    public Api.ChurnScreen screen(@RequestParam(required = false) Enums.RiskLevel risk, @RequestParam(required = false) Integer minPercent,
                                  @RequestParam(required = false) String search, @RequestParam(defaultValue = "false") boolean activeOnly,
                                  @RequestParam(defaultValue = "0") int page) {
        var filter = new ChurnQueryService.RiskFilter(risk, minPercent, search, activeOnly, page);
        return new Api.ChurnScreen(Api.PageOf.of(queries.search(filter)), queries.latestRun().orElse(null), queries.recentRuns(),
                scoring.isRunning(), retention.settings(), retention.recentCampaigns());
    }

    @PostMapping("/score")
    public ResponseEntity<Map<String, String>> scoreNow() {
        if (scoring.isRunning()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "Scoring is already running."));
        }
        scoring.scoreInBackground(Enums.RunTrigger.MANUAL);
        return ResponseEntity.accepted().body(Map.of("message", "Scoring started. Refresh in a moment to see new results."));
    }

    @PostMapping("/campaigns")
    public Views.CampaignResult launch(@RequestBody Api.CampaignLaunch body, @AuthenticationPrincipal AuthUser admin) {
        Forms.Campaign campaign = body.campaign() == null ? new Forms.Campaign() : body.campaign();
        Set<ConstraintViolation<Forms.Campaign>> problems = validator.validate(campaign);
        if (!problems.isEmpty()) {
            Map<String, String> fields = new LinkedHashMap<>();
            problems.forEach(p -> fields.putIfAbsent(p.getPropertyPath().toString(), p.getMessage()));
            throw new ApiProblem(HttpStatus.BAD_REQUEST, fields.values().iterator().next(), fields);
        }
        var filter = new ChurnQueryService.RiskFilter(body.risk(), body.minPercent(), body.search(), body.activeOnly(), 0);
        List<Long> targets = body.allMatching() ? queries.matchingCustomerIds(filter) : (body.selected() == null ? List.of() : body.selected());
        if (targets.isEmpty()) {
            throw ApiProblem.badRequest("Select at least one customer, or choose everyone in this list.");
        }
        return retention.launchManual(campaign, targets, body.risk() == null ? "MIXED" : body.risk().name(), admin.id());
    }

    @PutMapping("/automation")
    public Views.RetentionSettings automation(@Valid @RequestBody Forms.AutomationSettings form) {
        retention.updateSettings(form);
        return retention.settings();
    }
}
