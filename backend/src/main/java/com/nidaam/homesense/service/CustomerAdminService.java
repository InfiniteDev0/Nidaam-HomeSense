package com.nidaam.homesense.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.model.entity.ChurnPrediction;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.ScoringRun;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import com.nidaam.homesense.repository.UserRepository;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/** Customer lookup for the admin portal, with each customer's latest churn score beside their history. */
@Service
public class CustomerAdminService {

    private static final int PAGE_SIZE = 25;
    private static final TypeReference<List<MlDtos.Factor>> FACTORS = new TypeReference<>() {
    };

    public enum Sort { RECENT, SPEND, RISK }

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final AccountService accounts;
    private final RetentionService retention;
    private final ChurnQueryService churn;
    private final ChurnRepositories.Predictions predictions;
    private final CustomerRepositories.Orders orders;
    private final CustomerRepositories.Wishlist wishlist;
    private final CartService carts;
    private final ObjectMapper json;

    public CustomerAdminService(JdbcTemplate jdbc, UserRepository users, AccountService accounts, RetentionService retention,
                                ChurnQueryService churn, ChurnRepositories.Predictions predictions, CustomerRepositories.Orders orders,
                                CustomerRepositories.Wishlist wishlist, CartService carts, ObjectMapper json) {
        this.jdbc = jdbc;
        this.users = users;
        this.accounts = accounts;
        this.retention = retention;
        this.churn = churn;
        this.predictions = predictions;
        this.orders = orders;
        this.wishlist = wishlist;
        this.carts = carts;
        this.json = json;
    }

    public Api.PageOf<Api.AdminCustomerRow> search(String search, Enums.RiskLevel risk, Sort sort, int page) {
        Long runId = churn.latestRun().map(ScoringRun::getId).orElse(-1L);
        List<Object> args = new ArrayList<>(List.of(runId));
        StringBuilder where = new StringBuilder(" WHERE u.role = 'CUSTOMER'");
        if (StringUtils.hasText(search)) {
            String like = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ?)");
            args.add(like);
            args.add(like);
        }
        if (risk != null) {
            where.append(" AND p.risk_level = ?");
            args.add(risk.name());
        }
        String from = """
                 FROM users u
                 LEFT JOIN customer_metrics m ON m.user_id = u.id
                 LEFT JOIN churn_predictions p ON p.user_id = u.id AND p.run_id = ?
                """;
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        String order = switch (sort == null ? Sort.RECENT : sort) {
            case SPEND -> " ORDER BY m.total_spent DESC, u.id";
            case RISK -> " ORDER BY p.probability IS NULL, p.probability DESC, u.id";
            case RECENT -> " ORDER BY u.created_at DESC, u.id DESC";
        };

        int current = Math.max(page, 0);
        args.add(PAGE_SIZE);
        args.add(current * PAGE_SIZE);
        List<Api.AdminCustomerRow> rows = jdbc.query("""
                SELECT u.id, u.full_name, u.email, u.created_at, u.last_login_at, m.total_orders, m.total_spent, m.last_order_at,
                       p.risk_level, p.probability
                """ + from + where + order + " LIMIT ? OFFSET ?", (rs, n) -> {
            BigDecimal probability = rs.getBigDecimal("probability");
            String level = rs.getString("risk_level");
            return new Api.AdminCustomerRow(rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                    instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("last_login_at")), rs.getInt("total_orders"),
                    rs.getBigDecimal("total_spent") == null ? BigDecimal.ZERO : rs.getBigDecimal("total_spent"),
                    instant(rs.getTimestamp("last_order_at")), level == null ? null : Enums.RiskLevel.valueOf(level),
                    probability == null ? null : percent(probability));
        }, args.toArray());
        return Api.PageOf.of(new PageImpl<>(rows, PageRequest.of(current, PAGE_SIZE), total == null ? 0 : total));
    }

    @Transactional(readOnly = true)
    public Api.AdminCustomer detail(Long userId) {
        User user = users.findById(userId).filter(u -> u.getRole() == Enums.Role.CUSTOMER).orElseThrow(NoSuchElementException::new);
        Api.Account account = Api.Account.of(accounts.profile(user.getId()), retention.offerHistory(user.getId()));
        Optional<ChurnPrediction> prediction = churn.latestRun().flatMap(run -> predictions.findForUser(run.getId(), user.getId()));
        Api.Risk risk = prediction.map(p -> new Api.Risk(p.getRiskLevel(), percent(p.getProbability()), p.getDaysInactive(),
                factors(p.getTopFactors()), p.getScoredAt())).orElse(null);
        List<Api.OrderSummary> recent = orders.findTop10ByUserIdOrderByPlacedAtDesc(user.getId()).stream().map(Api.OrderSummary::of).toList();
        return new Api.AdminCustomer(account, risk, recent, wishlist.countByUserId(user.getId()), carts.itemCount(user.getId()));
    }

    private List<MlDtos.Factor> factors(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        try {
            return json.readValue(value, FACTORS);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static int percent(BigDecimal probability) {
        return probability.movePointRight(2).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
