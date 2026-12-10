package com.nidaam.homesense.dto;

import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.CustomerMetrics;
import com.nidaam.homesense.model.entity.CustomerProfile;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.model.entity.UserDevice;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Read models passed from services to templates. */
public final class Views {

    private Views() {
    }

    public record CatalogFilter(String q, String category, String type, Double minPrice, Double maxPrice,
                                List<String> tags, String sort, int page) {
    }

    public record RecommendedProduct(Product product, Product because) {
    }

    public record RecommendationFeed(List<RecommendedProduct> items, boolean personalised, boolean serviceAvailable) {
    }

    public record CartLine(Product product, int quantity, BigDecimal lineTotal, boolean available, int maxQuantity) {
    }

    public record CartView(List<CartLine> lines, BigDecimal subtotal, int itemCount, boolean allAvailable) {
        public boolean isEmpty() {
            return lines.isEmpty();
        }
    }

    public record CheckoutSummary(CartView cart, List<PromoOffer> offers, PromoOffer appliedOffer, BigDecimal subtotal,
                                  BigDecimal discount, BigDecimal shipping, BigDecimal total) {
    }

    public record ProfileView(User user, CustomerProfile profile, CustomerMetrics metrics, List<UserDevice> devices,
                              Set<String> preferredCategories, long tenureDays, String tenureLabel, Integer age) {
    }

    public record RatingBar(int stars, int count, int percent) {
    }

    public record CustomerRiskRow(Long userId, String fullName, String email, Instant memberSince, BigDecimal probability,
                                  int probabilityPercent, Enums.RiskLevel riskLevel, int daysInactive, List<MlDtos.Factor> factors, boolean hasActiveOffer) {
    }

    public record LabelledValue(String label, double value) {
    }

    public record RiskSegment(String label, String cssClass, long count, int percent) {
    }

    public record DashboardStats(double totalSales, long totalOrders, double averageOrderValue, long totalCustomers,
                                 long activeUsers, double activeRate, double churnRate, long churnedCustomers,
                                 long eligibleCustomers, List<LabelledValue> monthlySales, List<LabelledValue> topCategories,
                                 List<RiskSegment> riskSegments, long atRiskCustomers, Instant lastScoredAt) {
    }

    public record RetentionSettings(boolean enabled, int highDiscount, int mediumDiscount, int validDays, int cooldownDays) {
    }

    public record CampaignRow(Long id, String name, String targetRisk, int discountPercent, Enums.CampaignTrigger triggerType,
                              int recipients, long redeemed, int redemptionPercent, Instant createdAt) {
    }

    public record CampaignResult(int sent, int skipped) {
    }
}
