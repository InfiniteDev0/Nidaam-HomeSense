package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.Order;
import com.nidaam.homesense.model.entity.OrderItem;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import com.nidaam.homesense.repository.UserRepository;
import com.nidaam.homesense.web.ApiProblem;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

/** Order fulfilment for the admin portal: find orders, mark them delivered, or cancel them. */
@Service
public class OrderAdminService {

    private static final int PAGE_SIZE = 25;

    private final CustomerRepositories.Orders orders;
    private final CustomerRepositories.Payments payments;
    private final ChurnRepositories.Offers offers;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final MongoTemplate mongo;
    private final TransactionTemplate transaction;

    public OrderAdminService(CustomerRepositories.Orders orders, CustomerRepositories.Payments payments, ChurnRepositories.Offers offers,
                             UserRepository users, JdbcTemplate jdbc, MongoTemplate mongo, TransactionTemplate transaction) {
        this.orders = orders;
        this.payments = payments;
        this.offers = offers;
        this.users = users;
        this.jdbc = jdbc;
        this.mongo = mongo;
        this.transaction = transaction;
    }

    public Api.AdminOrders search(Enums.OrderStatus status, String search, int page) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (status != null) {
            where.append(" AND o.status = ?");
            args.add(status.name());
        }
        if (StringUtils.hasText(search)) {
            String like = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(o.order_number) LIKE ? OR LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        String from = " FROM orders o JOIN users u ON u.id = o.user_id LEFT JOIN payments p ON p.order_id = o.id";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());

        int current = Math.max(page, 0);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(PAGE_SIZE);
        pageArgs.add(current * PAGE_SIZE);
        List<Api.AdminOrderRow> rows = jdbc.query("""
                SELECT o.order_number, o.status, o.placed_at, o.total, o.user_id, u.full_name, u.email, o.payment_method, p.status AS payment_status,
                       (SELECT COALESCE(SUM(i.quantity), 0) FROM order_items i WHERE i.order_id = o.id) AS item_count
                """ + from + where + " ORDER BY o.placed_at DESC LIMIT ? OFFSET ?", (rs, n) -> row(rs), pageArgs.toArray());

        var pageOf = Api.PageOf.of(new PageImpl<>(rows, PageRequest.of(current, PAGE_SIZE), total == null ? 0 : total));
        return new Api.AdminOrders(pageOf, counts());
    }

    private static Api.AdminOrderRow row(ResultSet rs) throws SQLException {
        String paymentStatus = rs.getString("payment_status");
        return new Api.AdminOrderRow(rs.getString("order_number"), Enums.OrderStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("placed_at").toInstant(), rs.getBigDecimal("total"), rs.getInt("item_count"), rs.getLong("user_id"),
                rs.getString("full_name"), rs.getString("email"), Enums.PaymentMethod.valueOf(rs.getString("payment_method")),
                paymentStatus == null ? null : Enums.PaymentStatus.valueOf(paymentStatus));
    }

    private Api.OrderCounts counts() {
        long[] counts = new long[3];
        jdbc.query("SELECT status, COUNT(*) AS n FROM orders GROUP BY status", rs -> {
            counts[Enums.OrderStatus.valueOf(rs.getString("status")).ordinal()] = rs.getLong("n");
        });
        return new Api.OrderCounts(counts[0] + counts[1] + counts[2], counts[Enums.OrderStatus.CONFIRMED.ordinal()],
                counts[Enums.OrderStatus.DELIVERED.ordinal()], counts[Enums.OrderStatus.CANCELLED.ordinal()]);
    }

    public Api.AdminOrder detail(String orderNumber) {
        return transaction.execute(status -> {
            Order order = orders.findByOrderNumber(orderNumber).orElseThrow(NoSuchElementException::new);
            var customer = users.findById(order.getUserId()).orElseThrow();
            return new Api.AdminOrder(Api.OrderView.of(order, payments.findByOrderId(order.getId()).orElse(null)),
                    customer.getId(), customer.getFullName(), customer.getEmail());
        });
    }

    @CacheEvict(cacheNames = "dashboard", allEntries = true)
    public Api.AdminOrder changeStatus(String orderNumber, Enums.OrderStatus target) {
        if (target == Enums.OrderStatus.DELIVERED) {
            transaction.executeWithoutResult(status -> deliver(orderNumber));
        } else if (target == Enums.OrderStatus.CANCELLED) {
            List<OrderItem> returned = transaction.execute(status -> cancel(orderNumber));
            // Stock goes back only once the cancellation is committed in MySQL.
            if (returned != null) {
                returned.forEach(this::restock);
            }
        } else {
            throw ApiProblem.badRequest("An order can only be marked delivered or cancelled.");
        }
        return detail(orderNumber);
    }

    private void deliver(String orderNumber) {
        Order order = openOrder(orderNumber);
        Instant now = Instant.now();
        order.setStatus(Enums.OrderStatus.DELIVERED);
        order.setDeliveredAt(now);
        payments.findByOrderId(order.getId()).ifPresent(payment -> payment.markDelivered(now));
    }

    private List<OrderItem> cancel(String orderNumber) {
        Order order = openOrder(orderNumber);
        Instant now = Instant.now();
        order.setStatus(Enums.OrderStatus.CANCELLED);
        order.setCancelledAt(now);
        payments.findByOrderId(order.getId()).ifPresent(payment -> payment.markCancelled(now));
        if (order.getPromoCode() != null) {
            offers.findByCodeAndUserId(order.getPromoCode(), order.getUserId())
                    .filter(offer -> offer.getStatus() == Enums.OfferStatus.REDEEMED && offer.getExpiresAt().isAfter(now))
                    .ifPresent(PromoOffer::restore);
        }
        orders.flush();
        refreshMetrics(order.getUserId());
        return List.copyOf(order.getItems());
    }

    private Order openOrder(String orderNumber) {
        Order order = orders.findByOrderNumber(orderNumber).orElseThrow(NoSuchElementException::new);
        if (order.getStatus() != Enums.OrderStatus.CONFIRMED) {
            throw ApiProblem.conflict("Only confirmed orders can change. This one is already " + order.getStatus().name().toLowerCase() + ".");
        }
        return order;
    }

    /** Rebuilds the running totals from the orders that still count. */
    private void refreshMetrics(Long userId) {
        jdbc.update("""
                UPDATE customer_metrics m
                JOIN (SELECT COUNT(*) AS n, COALESCE(SUM(total), 0) AS spent, MIN(placed_at) AS first_at, MAX(placed_at) AS last_at,
                             SUM(promo_code IS NOT NULL) AS promos
                      FROM orders WHERE user_id = ? AND status <> 'CANCELLED') o
                SET m.total_orders = o.n, m.total_spent = o.spent,
                    m.avg_order_value = IF(o.n = 0, 0, ROUND(o.spent / o.n, 2)),
                    m.offers_redeemed = COALESCE(o.promos, 0), m.first_order_at = o.first_at, m.last_order_at = o.last_at,
                    m.updated_at = ?
                WHERE m.user_id = ?
                """, userId, Timestamp.from(Instant.now()), userId);
    }

    private void restock(OrderItem item) {
        Query query = Query.query(Criteria.where("_id").is(item.getProductId()));
        Update update = new Update().inc("stock", item.getQuantity()).inc("soldCount", -item.getQuantity()).set("updatedAt", Instant.now());
        mongo.updateFirst(query, update, Product.class);
    }
}
