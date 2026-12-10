package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.Cart;
import com.nidaam.homesense.model.entity.CartItem;
import com.nidaam.homesense.model.entity.CustomerMetrics;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.Order;
import com.nidaam.homesense.model.entity.OrderItem;
import com.nidaam.homesense.model.entity.Payment;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Places orders across two databases.
 *
 * Stock lives in MongoDB and orders in MySQL, so no single transaction can cover both.
 * Stock is reserved first, atomically per item, and any failure before the MySQL commit
 * returns what was reserved. The cart row lock stops double submits.
 */
@Service
public class CheckoutService {

    public static final class CheckoutException extends RuntimeException {
        public CheckoutException(String message) {
            super(message);
        }
    }

    private record Reservation(String productId, int quantity) {
    }

    public record PlacedOrder(Order order, List<OrderItem> items) {
    }

    static final BigDecimal FREE_SHIPPING_FROM = new BigDecimal("500");
    static final BigDecimal SHIPPING_FEE = new BigDecimal("39.00");

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter NUMBER_DATE = DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneOffset.UTC);

    private final CartService cartService;
    private final CustomerRepositories.Carts carts;
    private final CustomerRepositories.Orders orders;
    private final CustomerRepositories.Metrics metrics;
    private final CustomerRepositories.Payments payments;
    private final ChurnRepositories.Offers offers;
    private final CatalogRepositories.Products products;
    private final MongoTemplate mongo;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();

    public CheckoutService(CartService cartService, CustomerRepositories.Carts carts, CustomerRepositories.Orders orders,
                           CustomerRepositories.Metrics metrics, CustomerRepositories.Payments payments, ChurnRepositories.Offers offers,
                           CatalogRepositories.Products products,
                           MongoTemplate mongo, TransactionTemplate transaction) {
        this.cartService = cartService;
        this.carts = carts;
        this.orders = orders;
        this.metrics = metrics;
        this.payments = payments;
        this.offers = offers;
        this.products = products;
        this.mongo = mongo;
        this.transaction = transaction;
    }

    public Views.CheckoutSummary summary(Long userId, String offerCode) {
        Views.CartView cart = cartService.view(userId);
        Instant now = Instant.now();
        List<PromoOffer> available = offers.findByUserIdAndStatusOrderByCreatedAtDesc(userId, Enums.OfferStatus.ACTIVE).stream()
                .filter(offer -> offer.isUsable(now)).toList();
        PromoOffer applied = StringUtils.hasText(offerCode)
                ? available.stream().filter(offer -> offer.getCode().equalsIgnoreCase(offerCode.trim())).findFirst().orElse(null)
                : null;
        BigDecimal discount = discountOn(cart.subtotal(), applied);
        BigDecimal shipping = shippingFor(cart.subtotal());
        return new Views.CheckoutSummary(cart, available, applied, cart.subtotal(), discount, shipping, cart.subtotal().subtract(discount).add(shipping));
    }

    static BigDecimal discountOn(BigDecimal subtotal, PromoOffer offer) {
        if (offer == null) {
            return BigDecimal.ZERO;
        }
        return subtotal.multiply(BigDecimal.valueOf(offer.getDiscountPercent())).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    static BigDecimal shippingFor(BigDecimal subtotal) {
        return subtotal.signum() == 0 || subtotal.compareTo(FREE_SHIPPING_FROM) >= 0 ? BigDecimal.ZERO : SHIPPING_FEE;
    }

    public PlacedOrder placeOrder(Long userId, Forms.Checkout form) {
        List<Reservation> reserved = new ArrayList<>();
        try {
            return transaction.execute(status -> placeInTransaction(userId, form, reserved));
        } catch (RuntimeException failure) {
            reserved.forEach(this::release);
            throw failure;
        }
    }

    private PlacedOrder placeInTransaction(Long userId, Forms.Checkout form, List<Reservation> reserved) {
        Cart cart = carts.lockByUserId(userId).orElseThrow(() -> new CheckoutException("Your cart is empty."));
        if (cart.getItems().isEmpty()) {
            throw new CheckoutException("Your cart is empty.");
        }
        Instant now = Instant.now();
        PromoOffer offer = resolveOffer(userId, form.getOfferCode(), now);
        Map<String, Product> byId = products.findAllById(cart.getItems().stream().map(CartItem::getProductId).toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        Order order = new Order();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem item : cart.getItems()) {
            Product product = byId.get(item.getProductId());
            if (product == null || !product.isActive()) {
                throw new CheckoutException("An item in your cart is no longer available. Remove it to continue.");
            }
            reserve(product, item.getQuantity());
            reserved.add(new Reservation(product.getId(), item.getQuantity()));
            OrderItem line = new OrderItem(product.getId(), product.getName(), product.getCategory(), product.priceAsDecimal(), item.getQuantity());
            order.addItem(line);
            subtotal = subtotal.add(line.getLineTotal());
        }

        BigDecimal discount = discountOn(subtotal, offer);
        BigDecimal shipping = shippingFor(subtotal);
        BigDecimal total = subtotal.subtract(discount).add(shipping);
        order.setOrderNumber(newOrderNumber(now));
        order.setUserId(userId);
        order.setSubtotal(subtotal);
        order.setDiscountAmount(discount);
        order.setShippingFee(shipping);
        order.setTotal(total);
        order.setPromoCode(offer == null ? null : offer.getCode());
        order.setPaymentMethod(form.getPaymentMethod());
        order.setShipFullName(form.getShipFullName().trim());
        order.setShipPhone(form.getShipPhone().trim());
        order.setShipAddress(form.getShipAddress().trim());
        order.setShipCity(form.getShipCity().trim());
        order.setPlacedAt(now);
        orders.save(order);
        payments.save(new Payment(order.getId(), order.getPaymentMethod(), total, newReference(), now));

        if (offer != null) {
            offer.redeem(order.getId(), now);
        }
        CustomerMetrics customerMetrics = metrics.findById(userId).orElseGet(() -> new CustomerMetrics(userId));
        customerMetrics.recordOrder(total, offer != null, now);
        metrics.save(customerMetrics);
        cart.getItems().clear();
        cart.touch();
        return new PlacedOrder(order, List.copyOf(order.getItems()));
    }

    private PromoOffer resolveOffer(Long userId, String code, Instant now) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        return offers.findByCodeAndUserId(code.trim().toUpperCase(), userId).filter(offer -> offer.isUsable(now))
                .orElseThrow(() -> new CheckoutException("That offer has expired or cannot be used on this account."));
    }

    private void reserve(Product product, int quantity) {
        Query query = Query.query(Criteria.where("_id").is(product.getId()).and("active").is(true).and("stock").gte(quantity));
        Update update = new Update().inc("stock", -quantity).inc("soldCount", quantity).set("updatedAt", Instant.now());
        if (mongo.updateFirst(query, update, Product.class).getModifiedCount() == 0) {
            throw new CheckoutException("Sorry, " + product.getName() + " just sold out. Update your cart to continue.");
        }
    }

    private void release(Reservation reservation) {
        Query query = Query.query(Criteria.where("_id").is(reservation.productId()));
        mongo.updateFirst(query, new Update().inc("stock", reservation.quantity()).inc("soldCount", -reservation.quantity()), Product.class);
    }

    private String newReference() {
        StringBuilder reference = new StringBuilder("PAY-");
        for (int i = 0; i < 12; i++) {
            reference.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return reference.toString();
    }

    private String newOrderNumber(Instant now) {
        StringBuilder number = new StringBuilder("NH-").append(NUMBER_DATE.format(now)).append('-');
        for (int i = 0; i < 6; i++) {
            number.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return number.toString();
    }
}
