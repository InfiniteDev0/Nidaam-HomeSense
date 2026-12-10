package com.nidaam.homesense.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.ml.MlServiceClient;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.ScoringRun;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Scores every customer through the ML service and stores the results for the admin portal. */
@Service
public class ChurnScoringService {

    private static final Logger log = LoggerFactory.getLogger(ChurnScoringService.class);
    private static final int RUNS_TO_KEEP = 12;
    private static final String INSERT = """
            INSERT INTO churn_predictions (run_id, user_id, probability, risk_level, days_inactive, top_factors, scored_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

    private final MlServiceClient ml;
    private final UserRepository users;
    private final ChurnRepositories.Runs runs;
    private final RetentionService retention;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final int batchSize;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ChurnScoringService(MlServiceClient ml, UserRepository users, ChurnRepositories.Runs runs, RetentionService retention, JdbcTemplate jdbc,
                               ObjectMapper json, @Value("${homesense.churn.batch-size}") int batchSize) {
        this.ml = ml;
        this.users = users;
        this.runs = runs;
        this.retention = retention;
        this.jdbc = jdbc;
        this.json = json;
        this.batchSize = batchSize;
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Starts a background scoring pass. Returns immediately and does nothing if one is running. */
    @Async
    public void scoreInBackground(Enums.RunTrigger trigger) {
        score(trigger);
    }

    @Scheduled(cron = "${homesense.churn.cron}")
    public void scheduledScoring() {
        score(Enums.RunTrigger.SCHEDULED);
    }

    /** First start: tidy interrupted runs and make sure the admin portal has scores to show. */
    @EventListener(ApplicationReadyEvent.class)
    @Async
    public void onStartup() {
        jdbc.update("UPDATE scoring_runs SET status = 'FAILED', error_message = 'Interrupted by a restart', finished_at = UTC_TIMESTAMP() WHERE status = 'RUNNING'");
        if (!runs.existsByStatus(Enums.RunStatus.COMPLETED)) {
            score(Enums.RunTrigger.STARTUP);
        }
    }

    void score(Enums.RunTrigger trigger) {
        if (!running.compareAndSet(false, true)) {
            log.info("Churn scoring is already running; ignoring {} trigger", trigger);
            return;
        }
        ScoringRun run = runs.save(new ScoringRun(trigger));
        try {
            List<Long> customers = users.findIdsByRole(Enums.Role.CUSTOMER);
            int[] counts = new int[3];
            String version = null;
            for (int start = 0; start < customers.size(); start += batchSize) {
                List<Long> batch = customers.subList(start, Math.min(start + batchSize, customers.size()));
                MlDtos.ChurnResponse response = ml.predictChurn(new MlDtos.ChurnRequest(new ArrayList<>(batch)));
                if (response == null || response.predictions() == null) {
                    throw new IllegalStateException("The ML service returned no predictions");
                }
                version = response.modelVersion();
                store(run.getId(), response.predictions());
                for (MlDtos.Prediction prediction : response.predictions()) {
                    counts[Enums.RiskLevel.valueOf(prediction.riskLevel()).ordinal()]++;
                }
            }
            run.complete(version, counts[Enums.RiskLevel.HIGH.ordinal()], counts[Enums.RiskLevel.MEDIUM.ordinal()], counts[Enums.RiskLevel.LOW.ordinal()]);
            runs.save(run);
            // The first-boot pass only fills the portal; it must never send offers by itself.
            if (trigger != Enums.RunTrigger.STARTUP) {
                run.setOffersCreated(retention.runAutomated(run.getId()));
                runs.save(run);
            }
            pruneOldRuns();
            log.info("Churn scoring finished: {} customers, {} high risk, {} offers", run.getCustomersScored(), run.getHighCount(), run.getOffersCreated());
        } catch (RuntimeException e) {
            log.error("Churn scoring failed", e);
            jdbc.update("DELETE FROM churn_predictions WHERE run_id = ?", run.getId());
            run.fail(e.getMessage());
            runs.save(run);
        } finally {
            running.set(false);
        }
    }

    private void store(Long runId, List<MlDtos.Prediction> predictions) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.batchUpdate(INSERT, predictions, predictions.size(), (statement, prediction) -> {
            statement.setLong(1, runId);
            statement.setLong(2, prediction.customerId());
            statement.setDouble(3, prediction.probability());
            statement.setString(4, prediction.riskLevel());
            statement.setInt(5, prediction.daysInactive());
            statement.setString(6, toJson(prediction.topFactors()));
            statement.setTimestamp(7, now);
        });
    }

    private String toJson(List<MlDtos.Factor> factors) {
        try {
            return json.writeValueAsString(factors);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    /** Keeps storage bounded; predictions are removed by the foreign-key cascade. */
    private void pruneOldRuns() {
        jdbc.update("""
                DELETE FROM scoring_runs WHERE id NOT IN (
                  SELECT id FROM (SELECT id FROM scoring_runs ORDER BY id DESC LIMIT ?) AS keep_runs)
                """, RUNS_TO_KEEP);
    }
}
