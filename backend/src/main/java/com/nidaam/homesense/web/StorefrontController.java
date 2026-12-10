package com.nidaam.homesense.web;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.CatalogService;
import com.nidaam.homesense.service.ClickstreamService;
import com.nidaam.homesense.service.RecommendationService;
import com.nidaam.homesense.service.RetentionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class StorefrontController {

    private final CatalogService catalog;
    private final RetentionService retention;
    private final RecommendationService recommendations;
    private final ClickstreamService clickstream;

    public StorefrontController(CatalogService catalog, RetentionService retention, RecommendationService recommendations,
                                ClickstreamService clickstream) {
        this.catalog = catalog;
        this.retention = retention;
        this.recommendations = recommendations;
        this.clickstream = clickstream;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/home")
    public Api.Home home(@AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        Long userId = Visitor.customerId(user);
        clickstream.record(ClickstreamEvent.Type.PAGE_VIEW, userId, request, null, null, null);
        PromoOffer offer = null;
        if (userId != null) {
            List<PromoOffer> offers = retention.activeOffers(userId);
            offer = offers.isEmpty() ? null : offers.get(0);
        }
        return new Api.Home(catalog.bestSellers(), offer);
    }

    /** Personal picks for a signed-in customer; best sellers for everyone else. */
    @GetMapping("/recommendations")
    public Api.Feed recommendations(@RequestParam(required = false) String exclude, @AuthenticationPrincipal AuthUser user) {
        Long userId = Visitor.customerId(user);
        if (userId != null) {
            return Api.Feed.of(recommendations.forCustomer(userId, exclude));
        }
        List<Views.RecommendedProduct> items = catalog.bestSellers().stream()
                .filter(product -> !product.getId().equals(exclude))
                .map(product -> new Views.RecommendedProduct(product, null)).toList();
        return Api.Feed.of(new Views.RecommendationFeed(items, false, true));
    }
}
