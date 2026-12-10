package com.nidaam.homesense.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.document.Review;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.Order;
import com.nidaam.homesense.model.entity.OrderItem;
import com.nidaam.homesense.model.entity.Payment;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.model.entity.ScoringRun;
import com.nidaam.homesense.model.entity.UserDevice;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.ModelHealthService;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** JSON shapes returned by the REST API. Entities never leave the server directly when they hold private columns. */
public final class Api {

    private Api() {
    }

    public record PageOf<T>(List<T> items, int page, int totalPages, long totalItems) {
        public static <T> PageOf<T> of(Page<T> page) {
            return new PageOf<>(page.getContent(), page.getNumber(), page.getTotalPages(), page.getTotalElements());
        }

        public static <S, T> PageOf<T> of(Page<S> page, Function<S, T> mapper) {
            return new PageOf<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getTotalPages(), page.getTotalElements());
        }
    }

    // ---------------------------------------------------------------- identity
    public record Me(Long id, String email, String fullName, String firstName, Enums.Role role) {
        public static Me of(AuthUser user) {
            return new Me(user.id(), user.email(), user.fullName(), user.firstName(), user.role());
        }
    }

    public record Session(String token, long expiresInSeconds, Me user) {
    }

    public record LoginRequest(String email, String password) {
    }

    // --------------------------------------------------------------- storefront
    public record Home(List<Product> bestSellers, PromoOffer offer) {
    }

    public record ProductPage(Product product, List<Views.RatingBar> ratingBars, String reviewEligibility, boolean saved) {
    }

    public record ReviewView(String id, String authorName, int rating, String title, String body, boolean verifiedPurchase, Instant createdAt) {
        public static ReviewView of(Review review) {
            return new ReviewView(review.getId(), review.getAuthorName(), review.getRating(), review.getTitle(), review.getBody(),
                    review.isVerifiedPurchase(), review.getCreatedAt());
        }
    }

    public record Stock(int stock, String status, String label) {
    }

    public record Feed(String title, boolean personalised, boolean serviceAvailable, List<FeedItem> items) {
        public static Feed of(Views.RecommendationFeed feed) {
            String title = feed.personalised() ? "Recommended for you" : "Popular right now";
            return new Feed(title, feed.personalised(), feed.serviceAvailable(),
                    feed.items().stream().map(item -> new FeedItem(item.product(), item.because() == null ? null : item.because().getName())).toList());
        }
    }

    public record FeedItem(Product product, String becauseOf) {
    }

    public record HeaderCounts(int cartItems, long wishlistItems, long unreadOffers) {
    }

    // ------------------------------------------------------------------ orders
    public record OrderLine(String productId, String productName, String category, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        static OrderLine of(OrderItem item) {
            return new OrderLine(item.getProductId(), item.getProductName(), item.getCategory(), item.getUnitPrice(), item.getQuantity(), item.getLineTotal());
        }
    }

    public record PaymentView(Enums.PaymentMethod method, String methodLabel, Enums.PaymentStatus status, BigDecimal amount, String reference, Instant updatedAt) {
        public static PaymentView of(Payment payment) {
            return payment == null ? null : new PaymentView(payment.getMethod(), payment.getMethod().getLabel(), payment.getStatus(),
                    payment.getAmount(), payment.getReference(), payment.getUpdatedAt());
        }
    }

    public record OrderView(String orderNumber, Enums.OrderStatus status, Instant placedAt, Instant deliveredAt, Instant cancelledAt,
                            BigDecimal subtotal, BigDecimal discountAmount, BigDecimal shippingFee, BigDecimal total, String promoCode,
                            String shipFullName, String shipPhone, String shipAddress, String shipCity,
                            List<OrderLine> items, PaymentView payment) {
        public static OrderView of(Order order, Payment payment) {
            return new OrderView(order.getOrderNumber(), order.getStatus(), order.getPlacedAt(), order.getDeliveredAt(), order.getCancelledAt(),
                    order.getSubtotal(), order.getDiscountAmount(), order.getShippingFee(), order.getTotal(), order.getPromoCode(),
                    order.getShipFullName(), order.getShipPhone(), order.getShipAddress(), order.getShipCity(),
                    order.getItems().stream().map(OrderLine::of).toList(), PaymentView.of(payment));
        }
    }

    public record OrderSummary(String orderNumber, Enums.OrderStatus status, Instant placedAt, BigDecimal total) {
        public static OrderSummary of(Order order) {
            return new OrderSummary(order.getOrderNumber(), order.getStatus(), order.getPlacedAt(), order.getTotal());
        }
    }

    public record PlacedOrder(String orderNumber) {
    }

    // ----------------------------------------------------------------- account
    public record DeviceView(String deviceType, String browser, String os, Instant firstSeenAt, Instant lastSeenAt) {
        public static DeviceView of(UserDevice device) {
            return new DeviceView(device.getDeviceType(), device.getBrowser(), device.getOs(), device.getFirstSeenAt(), device.getLastSeenAt());
        }
    }

    public record Account(Long id, String fullName, String email, Instant memberSince, String tenureLabel, long tenureDays, Integer age,
                          String gender, LocalDate dateOfBirth, String maritalStatus, String phone, String addressLine, String city,
                          Set<String> preferredCategories, int totalOrders, BigDecimal totalSpent, BigDecimal averageOrderValue,
                          Instant lastOrderAt, List<DeviceView> devices, List<PromoOffer> offers) {
        public static Account of(Views.ProfileView view, List<PromoOffer> offers) {
            var user = view.user();
            var profile = view.profile();
            var metrics = view.metrics();
            return new Account(user.getId(), user.getFullName(), user.getEmail(), user.getCreatedAt(), view.tenureLabel(), view.tenureDays(),
                    view.age(), profile.getGender(), profile.getDateOfBirth(), profile.getMaritalStatus(), profile.getPhone(),
                    profile.getAddressLine(), profile.getCity(), view.preferredCategories(), metrics.getTotalOrders(), metrics.getTotalSpent(),
                    metrics.getAvgOrderValue(), metrics.getLastOrderAt(), view.devices().stream().map(DeviceView::of).toList(), offers);
        }
    }

    // ------------------------------------------------------------------- admin
    public record ChurnScreen(PageOf<Views.CustomerRiskRow> rows, ScoringRun run, List<ScoringRun> recentRuns, boolean scoringRunning,
                              Views.RetentionSettings settings, List<Views.CampaignRow> campaigns) {
    }

    public record CampaignLaunch(Forms.Campaign campaign, List<Long> selected, boolean allMatching, Enums.RiskLevel risk,
                                 Integer minPercent, String search, boolean activeOnly) {
    }

    public record AdminOrderRow(String orderNumber, Enums.OrderStatus status, Instant placedAt, BigDecimal total, int items,
                                Long customerId, String customerName, String customerEmail,
                                Enums.PaymentMethod paymentMethod, Enums.PaymentStatus paymentStatus) {
    }

    public record AdminOrder(OrderView order, Long customerId, String customerName, String customerEmail) {
    }

    public record OrderCounts(long all, long confirmed, long delivered, long cancelled) {
    }

    public record AdminOrders(PageOf<AdminOrderRow> orders, OrderCounts counts) {
    }

    public record AdminCustomerRow(Long id, String fullName, String email, Instant memberSince, Instant lastLoginAt, int totalOrders,
                                   BigDecimal totalSpent, Instant lastOrderAt, Enums.RiskLevel riskLevel, Integer riskPercent) {
    }

    public record Risk(Enums.RiskLevel level, int percent, int daysInactive, List<MlDtos.Factor> factors, Instant scoredAt) {
    }

    public record AdminCustomer(Account account, Risk risk, List<OrderSummary> recentOrders, long wishlistItems, int cartItems) {
    }

    public record StatusChange(Enums.OrderStatus status) {
    }

    public record StockChange(int stock) {
    }

    public record ModelScreen(ModelHealthService.ServiceStatus status, JsonNode metrics) {
    }
}
