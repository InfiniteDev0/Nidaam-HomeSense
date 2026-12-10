package com.nidaam.homesense.web;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.OrderItem;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.CartService;
import com.nidaam.homesense.service.CheckoutService;
import com.nidaam.homesense.service.ClickstreamService;
import com.nidaam.homesense.service.RecommendationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/api")
public class CartController {

    public record CartLine(String productId, Integer quantity) {
    }

    private final CartService carts;
    private final CheckoutService checkout;
    private final ClickstreamService clickstream;
    private final RecommendationService recommendations;

    public CartController(CartService carts, CheckoutService checkout, ClickstreamService clickstream, RecommendationService recommendations) {
        this.carts = carts;
        this.checkout = checkout;
        this.clickstream = clickstream;
        this.recommendations = recommendations;
    }

    @GetMapping("/cart")
    public Views.CartView cart(@AuthenticationPrincipal AuthUser user) {
        return carts.view(user.id());
    }

    @PostMapping("/cart/items")
    public Views.CartView add(@RequestBody CartLine line, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        int quantity = line.quantity() == null ? 1 : line.quantity();
        Optional<Product> added = carts.add(user.id(), line.productId(), quantity);
        if (added.isEmpty()) {
            throw ApiProblem.conflict("Sorry, that item is out of stock.");
        }
        clickstream.record(ClickstreamEvent.Type.ADD_TO_CART, user.id(), request, line.productId(), added.get().getCategory(), null);
        recommendations.invalidate(user.id());
        return carts.view(user.id());
    }

    @PatchMapping("/cart/items/{productId}")
    public Views.CartView update(@PathVariable String productId, @RequestBody CartLine line, @AuthenticationPrincipal AuthUser user) {
        carts.setQuantity(user.id(), productId, line.quantity() == null ? 1 : line.quantity());
        return carts.view(user.id());
    }

    @DeleteMapping("/cart/items/{productId}")
    public Views.CartView remove(@PathVariable String productId, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        carts.remove(user.id(), productId);
        clickstream.record(ClickstreamEvent.Type.REMOVE_FROM_CART, user.id(), request, productId, null, null);
        recommendations.invalidate(user.id());
        return carts.view(user.id());
    }

    @GetMapping("/checkout")
    public Views.CheckoutSummary summary(@RequestParam(required = false) String offer, @AuthenticationPrincipal AuthUser user) {
        return checkout.summary(user.id(), offer);
    }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public Api.PlacedOrder placeOrder(@Valid @RequestBody Forms.Checkout form, @AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        CheckoutService.PlacedOrder placed = checkout.placeOrder(user.id(), form);
        for (OrderItem item : placed.items()) {
            clickstream.record(ClickstreamEvent.Type.PURCHASE, user.id(), request, item.getProductId(), item.getCategory(), null);
        }
        recommendations.invalidate(user.id());
        return new Api.PlacedOrder(placed.order().getOrderNumber());
    }
}
