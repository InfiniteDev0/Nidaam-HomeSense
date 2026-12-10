package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Category;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.ScoringRun;
import com.nidaam.homesense.repository.UserRepository;
import org.bson.Document;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Business intelligence figures for the admin dashboard, cached for a minute. */
@Service
public class DashboardService {

    private static final int ACTIVE_DAYS = 30;
    private static final int CHURN_DAYS = 90;
    private static final int MONTHS_SHOWN = 12;
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);

    private final JdbcTemplate jdbc;
    private final MongoTemplate mongo;
    private final UserRepository users;
    private final CatalogService catalog;
    private final ChurnQueryService churn;

    public DashboardService(JdbcTemplate jdbc, MongoTemplate mongo, UserRepository users, CatalogService catalog, ChurnQueryService churn) {
        this.jdbc = jdbc;
        this.mongo = mongo;
        this.users = users;
        this.catalog = catalog;
        this.churn = churn;
    }

    @Cacheable("dashboard")
    public Views.DashboardStats stats() {
        Instant now = Instant.now();
        Map<String, Object> sales = jdbc.queryForMap("SELECT COALESCE(SUM(total), 0) AS revenue, COUNT(*) AS orders FROM orders WHERE status <> 'CANCELLED'");
        double revenue = ((Number) sales.get("revenue")).doubleValue();
        long orders = ((Number) sales.get("orders")).longValue();
        long customers = users.countByRole(Enums.Role.CUSTOMER);

        long active = activeCustomers(now.minus(Duration.ofDays(ACTIVE_DAYS))).size();
        List<Long> eligible = users.findIdsByRoleRegisteredBefore(Enums.Role.CUSTOMER, now.minus(Duration.ofDays(CHURN_DAYS)));
        Set<Long> recentlyActive = activeCustomers(now.minus(Duration.ofDays(CHURN_DAYS)));
        long churned = eligible.stream().filter(id -> !recentlyActive.contains(id)).count();

        Optional<ScoringRun> run = churn.latestRun();
        List<Views.RiskSegment> segments = riskSegments(run);
        return new Views.DashboardStats(revenue, orders, orders == 0 ? 0 : revenue / orders, customers, active,
                customers == 0 ? 0 : 100.0 * active / customers, eligible.isEmpty() ? 0 : 100.0 * churned / eligible.size(), churned, eligible.size(),
                monthlySales(), topCategories(), segments, run.map(this::reachableAtRisk).orElse(0L),
                run.map(ScoringRun::getFinishedAt).orElse(null));
    }

    /** High or medium risk customers seen recently enough for a retention offer to reach them. */
    private long reachableAtRisk(ScoringRun run) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM churn_predictions
                WHERE run_id = ? AND risk_level IN ('HIGH', 'MEDIUM') AND days_inactive <= ?
                """, Long.class, run.getId(), CHURN_DAYS);
        return count == null ? 0 : count;
    }

    private Set<Long> activeCustomers(Instant since) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("ts").gte(since).and("userId").ne(null)),
                Aggregation.group("userId"));
        Set<Long> ids = new HashSet<>();
        for (Document row : mongo.aggregate(aggregation, "clickstream_events", Document.class).getMappedResults()) {
            ids.add(((Number) row.get("_id")).longValue());
        }
        return ids;
    }

    private List<Views.LabelledValue> monthlySales() {
        Map<String, Double> byMonth = new LinkedHashMap<>();
        jdbc.query("""
                SELECT DATE_FORMAT(placed_at, '%Y-%m') AS month, SUM(total) AS revenue FROM orders
                WHERE status <> 'CANCELLED' AND placed_at >= ? GROUP BY month
                """, rs -> {
            byMonth.put(rs.getString("month"), rs.getDouble("revenue"));
        }, YearMonth.now(ZoneOffset.UTC).minusMonths(MONTHS_SHOWN - 1L).atDay(1).toString());
        List<Views.LabelledValue> series = new ArrayList<>();
        YearMonth month = YearMonth.now(ZoneOffset.UTC).minusMonths(MONTHS_SHOWN - 1L);
        for (int i = 0; i < MONTHS_SHOWN; i++, month = month.plusMonths(1)) {
            // The newest month is incomplete, so its lower total must not read as a sales drop.
            String label = month.format(MONTH_LABEL) + (i == MONTHS_SHOWN - 1 ? " so far" : "");
            series.add(new Views.LabelledValue(label, byMonth.getOrDefault(month.toString(), 0.0)));
        }
        return series;
    }

    private List<Views.LabelledValue> topCategories() {
        Map<String, String> names = catalog.categories().stream().collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));
        return jdbc.query("""
                SELECT i.category, SUM(i.line_total) AS revenue FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE o.status <> 'CANCELLED' GROUP BY i.category ORDER BY revenue DESC
                """, (rs, n) -> new Views.LabelledValue(names.getOrDefault(rs.getString("category"), rs.getString("category")), rs.getDouble("revenue")));
    }

    private static List<Views.RiskSegment> riskSegments(Optional<ScoringRun> run) {
        if (run.isEmpty() || run.get().getCustomersScored() == 0) {
            return List.of();
        }
        ScoringRun r = run.get();
        Function<Integer, Integer> share = count -> Math.round(100f * count / r.getCustomersScored());
        return List.of(new Views.RiskSegment("High risk", "risk-high", r.getHighCount(), share.apply(r.getHighCount())),
                new Views.RiskSegment("Medium risk", "risk-medium", r.getMediumCount(), share.apply(r.getMediumCount())),
                new Views.RiskSegment("Low risk", "risk-low", r.getLowCount(), share.apply(r.getLowCount())));
    }
}
