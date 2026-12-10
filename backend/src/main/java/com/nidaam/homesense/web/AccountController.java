package com.nidaam.homesense.web;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.AccountService;
import com.nidaam.homesense.service.CartService;
import com.nidaam.homesense.service.ClickstreamService;
import com.nidaam.homesense.service.OrderService;
import com.nidaam.homesense.service.RecommendationService;
import com.nidaam.homesense.service.RetentionService;
import com.nidaam.homesense.service.WishlistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Everything a signed-in customer owns: profile, offers, orders and wishlist. */
@RestController
public class AccountController {

    private final AccountService accounts;
    private final RetentionService retention;
    private final OrderService orders;
    private final WishlistService wishlist;
    private final CartService carts;
    private final RecommendationService recommendations;
    private final ClickstreamService clickstream;

    public AccountController(AccountService accounts, RetentionService retention, OrderService orders, WishlistService wishlist,
                             CartService carts, RecommendationService recommendations, ClickstreamService clickstream) {
        this.accounts = accounts;
        this.retention = retention;
        this.orders = orders;
        this.wishlist = wishlist;
        this.carts = carts;
        this.recommendations = recommendations;
        this.clickstream = clickstream;
    }

    @GetMapping("/api/account")
    public Api.Account account(@AuthenticationPrincipal AuthUser user) {
        return Api.Account.of(accounts.profile(user.id()), retention.offerHistory(user.id()));
    }

    @PutMapping("/api/account")
    public Api.Account update(@Valid @RequestBody Forms.Profile form, @AuthenticationPrincipal AuthUser user) {
        accounts.updateProfile(user.id(), form);
        recommendations.invalidate(user.id());
        return account(user);
    }

    /** Small numbers for the store header. */
    @GetMapping("/api/account/counts")
    public Api.HeaderCounts counts(@AuthenticationPrincipal AuthUser user) {
        return new Api.HeaderCounts(carts.itemCount(user.id()), wishlist.count(user.id()), retention.unreadCount(user.id()));
    }

    @PostMapping("/api/account/offers/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void offersSeen(@AuthenticationPrincipal AuthUser user) {
        retention.markAllRead(user.id());
    }

    @GetMapping("/api/orders")
    public Api.PageOf<Api.OrderSummary> orders(@RequestParam(defaultValue = "0") int page, @AuthenticationPrincipal AuthUser user) {
        return orders.history(user.id(), page);
    }

    @GetMapping("/api/orders/{number}")
    public Api.OrderView order(@PathVariable String number, @AuthenticationPrincipal AuthUser user) {
        return orders.detail(user.id(), number);
    }

    @GetMapping("/api/wishlist")
    public List<Product> wishlist(@AuthenticationPrincipal AuthUser user) {
        return wishlist.products(user.id());
    }

    @PutMapping("/api/wishlist/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(@PathVariable String productId, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        wishlist.add(user.id(), productId).ifPresent(product -> {
            clickstream.record(ClickstreamEvent.Type.WISHLIST_ADD, user.id(), request, productId, product.getCategory(), null);
            recommendations.invalidate(user.id());
        });
    }

    @DeleteMapping("/api/wishlist/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsave(@PathVariable String productId, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        if (wishlist.remove(user.id(), productId)) {
            clickstream.record(ClickstreamEvent.Type.WISHLIST_REMOVE, user.id(), request, productId, null, null);
        }
    }
}
