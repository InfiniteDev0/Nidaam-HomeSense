package com.nidaam.homesense.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.ml.MlDtos;
import com.nidaam.homesense.ml.MlServiceClient;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.repository.CatalogRepositories;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Personalised product feeds. Results are cached briefly, and if the ML service is slow
 * or unavailable the shopper gets best sellers instead of a broken or delayed page.
 */
@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);
    private static final int FEED_SIZE = 12;
    private static final int FETCH_SIZE = 24;
    public static final int SIMILAR_SIZE = 8;

    private final MlServiceClient ml;
    private final CatalogService catalog;
    private final CatalogRepositories.Products products;
    private final AccountService accounts;
    private final CartService cart;
    private final Cache<Long, Views.RecommendationFeed> feeds;

    public RecommendationService(MlServiceClient ml, CatalogService catalog, CatalogRepositories.Products products, AccountService accounts,
                                 CartService cart, @Value("${homesense.recommendations.cache-seconds}") long cacheSeconds) {
        this.ml = ml;
        this.catalog = catalog;
        this.products = products;
        this.accounts = accounts;
        this.cart = cart;
        this.feeds = Caffeine.newBuilder().maximumSize(5000).expireAfterWrite(Duration.ofSeconds(cacheSeconds)).build();
    }

    public Views.RecommendationFeed forCustomer(Long userId, String excludeProductId) {
        Views.RecommendationFeed feed = feeds.get(userId, this::loadFeed);
        List<Views.RecommendedProduct> visible = feed.items().stream()
                .filter(item -> !item.product().getId().equals(excludeProductId))
                .limit(FEED_SIZE).toList();
        return new Views.RecommendationFeed(visible, feed.personalised(), feed.serviceAvailable());
    }

    public void invalidate(Long userId) {
        feeds.invalidate(userId);
    }

    private Views.RecommendationFeed loadFeed(Long userId) {
        List<String> preferred = accounts.preferredCategories(userId);
        try {
            MlDtos.RecommendationResponse response = ml.recommendations(
                    new MlDtos.RecommendationRequest(userId, FETCH_SIZE, cart.productIds(userId), preferred));
            if (response == null || response.items() == null || response.items().isEmpty()) {
                return fallback(preferred, true);
            }
            Set<String> ids = new LinkedHashSet<>();
            response.items().forEach(item -> {
                ids.add(item.productId());
                if (item.becauseProductId() != null) {
                    ids.add(item.becauseProductId());
                }
            });
            Map<String, Product> byId = loadById(ids);
            List<Views.RecommendedProduct> items = response.items().stream()
                    .filter(item -> isBuyable(byId.get(item.productId())))
                    .map(item -> new Views.RecommendedProduct(byId.get(item.productId()), byId.get(item.becauseProductId())))
                    .toList();
            return new Views.RecommendationFeed(items, "hybrid".equals(response.source()), true);
        } catch (RestClientException e) {
            log.warn("Recommendation service unavailable, showing best sellers: {}", e.getMessage());
            return fallback(preferred, false);
        }
    }

    private Views.RecommendationFeed fallback(List<String> preferred, boolean serviceAvailable) {
        List<Views.RecommendedProduct> items = catalog.bestSellersIn(preferred).stream()
                .map(product -> new Views.RecommendedProduct(product, null)).toList();
        return new Views.RecommendationFeed(items, false, serviceAvailable);
    }

    /** Alternatives to a product, nudged by what else was viewed in this browsing session. */
    public List<Product> similar(Product product, List<String> recentlyViewed, Long userId) {
        List<String> exclude = userId == null ? List.of() : cart.productIds(userId);
        try {
            MlDtos.SimilarResponse response = ml.similarItems(
                    new MlDtos.SimilarRequest(product.getId(), recentlyViewed, exclude, SIMILAR_SIZE * 2));
            if (response != null && response.items() != null && !response.items().isEmpty()) {
                List<String> ids = response.items().stream().map(MlDtos.Item::productId).toList();
                Map<String, Product> byId = loadById(ids);
                List<Product> items = ids.stream().map(byId::get).filter(this::isBuyable).limit(SIMILAR_SIZE).toList();
                if (!items.isEmpty()) {
                    return items;
                }
            }
        } catch (RestClientException e) {
            log.warn("Similar-items service unavailable, showing same-category items: {}", e.getMessage());
        }
        // Also covers new products, which the model has not been trained on yet.
        return catalog.sameCategory(product).stream().filter(p -> !new HashSet<>(exclude).contains(p.getId())).limit(SIMILAR_SIZE).toList();
    }

    private Map<String, Product> loadById(Collection<String> ids) {
        return products.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Function.identity()));
    }

    private boolean isBuyable(Product product) {
        return product != null && product.isActive() && product.getStock() > 0;
    }
}
