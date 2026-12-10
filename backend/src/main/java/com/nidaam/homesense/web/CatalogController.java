package com.nidaam.homesense.web;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Category;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.CatalogService;
import com.nidaam.homesense.service.ClickstreamService;
import com.nidaam.homesense.service.RecentlyViewed;
import com.nidaam.homesense.service.RecommendationService;
import com.nidaam.homesense.service.ReviewService;
import com.nidaam.homesense.service.WishlistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.NoSuchElementException;

/** Public catalogue: browsing, search, product pages and reviews. */
@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final CatalogService catalog;
    private final ReviewService reviews;
    private final WishlistService wishlist;
    private final RecommendationService recommendations;
    private final RecentlyViewed recentlyViewed;
    private final ClickstreamService clickstream;

    public CatalogController(CatalogService catalog, ReviewService reviews, WishlistService wishlist, RecommendationService recommendations,
                             RecentlyViewed recentlyViewed, ClickstreamService clickstream) {
        this.catalog = catalog;
        this.reviews = reviews;
        this.wishlist = wishlist;
        this.recommendations = recommendations;
        this.recentlyViewed = recentlyViewed;
        this.clickstream = clickstream;
    }

    @GetMapping("/categories")
    public List<Category> categories() {
        return catalog.categories();
    }

    @GetMapping("/tags")
    public List<String> tags() {
        return catalog.popularTags();
    }

    @GetMapping("/best-sellers")
    public List<Product> bestSellers() {
        return catalog.bestSellers();
    }

    @GetMapping("/products")
    public Api.PageOf<Product> search(@RequestParam(required = false) String q, @RequestParam(required = false) String category,
                                      @RequestParam(required = false) String type, @RequestParam(required = false) Double minPrice,
                                      @RequestParam(required = false) Double maxPrice, @RequestParam(required = false) List<String> tags,
                                      @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
                                      @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        Views.CatalogFilter filter = new Views.CatalogFilter(q, category, type, minPrice, maxPrice, tags, sort, page);
        if (page == 0) {
            Long userId = Visitor.customerId(user);
            if (StringUtils.hasText(q)) {
                clickstream.record(ClickstreamEvent.Type.SEARCH, userId, request, null, category, q.trim());
            } else {
                clickstream.record(ClickstreamEvent.Type.PAGE_VIEW, userId, request, null, category, null);
            }
        }
        return Api.PageOf.of(catalog.search(filter));
    }

    @GetMapping("/products/{id}")
    public Api.ProductPage product(@PathVariable String id, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        Product product = catalog.findActive(id).orElseThrow(NoSuchElementException::new);
        Long userId = Visitor.customerId(user);
        clickstream.record(ClickstreamEvent.Type.PRODUCT_VIEW, userId, request, id, product.getCategory(), null);
        recentlyViewed.add(Visitor.visitId(request), id);
        String eligibility = userId == null ? null : reviews.eligibility(userId, id).name();
        return new Api.ProductPage(product, reviews.ratingBars(id), eligibility, wishlist.contains(userId, id));
    }

    @GetMapping("/products/{id}/reviews")
    public Api.PageOf<Api.ReviewView> reviews(@PathVariable String id, @RequestParam(defaultValue = "0") int page) {
        return Api.PageOf.of(reviews.recent(id, Math.max(page, 0)), Api.ReviewView::of);
    }

    @PostMapping("/products/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public void addReview(@PathVariable String id, @Valid @RequestBody Forms.ReviewForm form, @AuthenticationPrincipal AuthUser user) {
        catalog.findActive(id).orElseThrow(NoSuchElementException::new);
        if (!reviews.add(user.id(), user.fullName(), id, form)) {
            throw ApiProblem.conflict("You can review items you have bought, once per item.");
        }
    }

    /** Polled by the product page while it is open. */
    @GetMapping("/products/{id}/stock")
    public ResponseEntity<Api.Stock> stock(@PathVariable String id) {
        Product product = catalog.findActive(id).orElseThrow(NoSuchElementException::new);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Api.Stock(product.getStock(), product.getStockStatus(), product.getStockLabel()));
    }

    @GetMapping("/products/{id}/similar")
    public List<Product> similar(@PathVariable String id, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        Product product = catalog.findActive(id).orElseThrow(NoSuchElementException::new);
        return recommendations.similar(product, recentlyViewed.get(Visitor.visitId(request)), Visitor.customerId(user));
    }
}
