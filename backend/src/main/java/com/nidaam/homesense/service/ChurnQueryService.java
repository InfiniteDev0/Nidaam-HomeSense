package com.nidaam.homesense.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.model.entity.ChurnPrediction;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.ScoringRun;
import com.nidaam.homesense.repository.ChurnRepositories;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Read side of churn monitoring: filtering stored scores for the admin portal. */
@Service
public class ChurnQueryService {

    public record RiskFilter(Enums.RiskLevel risk, Integer minPercent, String search, boolean activeOnly, int page) {
        BigDecimal minProbability() {
            return minPercent == null ? BigDecimal.ZERO : BigDecimal.valueOf(minPercent, 2);
        }

        String searchPattern() {
            return StringUtils.hasText(search) ? "%" + search.trim().toLowerCase() + "%" : null;
        }
    }

    private static final int PAGE_SIZE = 25;
    private static final TypeReference<List<MlDtos.Factor>> FACTORS = new TypeReference<>() {
    };

    private final ChurnRepositories.Runs runs;
    private final ChurnRepositories.Predictions predictions;
    private final RetentionService retention;
    private final ObjectMapper json;

    public ChurnQueryService(ChurnRepositories.Runs runs, ChurnRepositories.Predictions predictions, RetentionService retention, ObjectMapper json) {
        this.runs = runs;
        this.predictions = predictions;
        this.retention = retention;
        this.json = json;
    }

    public Optional<ScoringRun> latestRun() {
        return runs.findFirstByStatusOrderByIdDesc(Enums.RunStatus.COMPLETED);
    }

    public List<ScoringRun> recentRuns() {
        return runs.findTop10ByOrderByIdDesc();
    }

    @Transactional(readOnly = true)
    public Page<Views.CustomerRiskRow> search(RiskFilter filter) {
        PageRequest pageable = PageRequest.of(Math.max(filter.page(), 0), PAGE_SIZE);
        Optional<ScoringRun> run = latestRun();
        if (run.isEmpty()) {
            return Page.empty(pageable);
        }
        Page<ChurnPrediction> page = predictions.search(run.get().getId(), filter.risk(), filter.minProbability(), filter.searchPattern(), filter.activeOnly(), pageable);
        Set<Long> withOffer = retention.withActiveOffer(page.getContent().stream().map(p -> p.getUser().getId()).toList());
        List<Views.CustomerRiskRow> rows = page.getContent().stream().map(p -> new Views.CustomerRiskRow(
                p.getUser().getId(), p.getUser().getFullName(), p.getUser().getEmail(), p.getUser().getCreatedAt(), p.getProbability(),
                p.getProbability().movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).intValue(), p.getRiskLevel(), p.getDaysInactive(),
                parseFactors(p.getTopFactors()), withOffer.contains(p.getUser().getId()))).toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    /** All customers matching a filter, for "send to everyone in this list". */
    @Transactional(readOnly = true)
    public List<Long> matchingCustomerIds(RiskFilter filter) {
        return latestRun().map(run -> predictions.searchIds(run.getId(), filter.risk(), filter.minProbability(), filter.searchPattern(), filter.activeOnly())).orElse(List.of());
    }

    private List<MlDtos.Factor> parseFactors(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        try {
            return json.readValue(value, FACTORS);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}
