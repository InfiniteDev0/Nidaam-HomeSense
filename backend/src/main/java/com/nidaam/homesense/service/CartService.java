package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.Cart;
import com.nidaam.homesense.model.entity.CartItem;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CartService {

    public static final int MAX_PER_ITEM = 10;

    private final CustomerRepositories.Carts carts;
    private final CatalogRepositories.Products products;

    public CartService(CustomerRepositories.Carts carts, CatalogRepositories.Products products) {
        this.carts = carts;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Views.CartView view(Long userId) {
        List<CartItem> items = carts.findByUserId(userId).map(Cart::getItems).orElse(List.of());
        return toView(items);
    }

    private Views.CartView toView(List<CartItem> items) {
        Map<String, Product> byId = products.findAllById(items.stream().map(CartItem::getProductId).toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<Views.CartLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int count = 0;
        boolean allAvailable = true;
        for (CartItem item : items) {
            Product product = byId.get(item.getProductId());
            if (product == null) {
                allAvailable = false;
                continue;
            }
            boolean available = product.isActive() && product.getStock() >= item.getQuantity();
            allAvailable &= available;
            BigDecimal lineTotal = product.priceAsDecimal().multiply(BigDecimal.valueOf(item.getQuantity()));
            lines.add(new Views.CartLine(product, item.getQuantity(), lineTotal, available, Math.min(MAX_PER_ITEM, Math.max(product.getStock(), 1))));
            subtotal = subtotal.add(lineTotal);
            count += item.getQuantity();
        }
        return new Views.CartView(lines, subtotal, count, allAvailable);
    }

    @Transactional(readOnly = true)
    public int itemCount(Long userId) {
        return carts.countItems(userId);
    }

    @Transactional(readOnly = true)
    public List<String> productIds(Long userId) {
        return carts.findByUserId(userId).map(cart -> cart.getItems().stream().map(CartItem::getProductId).toList()).orElse(List.of());
    }

    /** Adds to the cart, never beyond available stock. Returns the product, or empty if unavailable. */
    @Transactional
    public Optional<Product> add(Long userId, String productId, int quantity) {
        Optional<Product> found = products.findById(productId).filter(p -> p.isActive() && p.getStock() > 0);
        found.ifPresent(product -> {
            Cart cart = carts.findByUserId(userId).orElseGet(() -> carts.save(new Cart(userId)));
            int requested = Math.max(quantity, 1);
            Optional<CartItem> existing = cart.find(productId);
            int total = existing.map(CartItem::getQuantity).orElse(0) + requested;
            int allowed = Math.min(Math.min(total, MAX_PER_ITEM), product.getStock());
            existing.ifPresentOrElse(item -> item.setQuantity(allowed), () -> cart.getItems().add(new CartItem(cart, productId, allowed)));
            cart.touch();
        });
        return found;
    }

    @Transactional
    public void setQuantity(Long userId, String productId, int quantity) {
        carts.findByUserId(userId).ifPresent(cart -> cart.find(productId).ifPresent(item -> {
            if (quantity <= 0) {
                cart.getItems().remove(item);
            } else {
                int stock = products.findById(productId).map(Product::getStock).orElse(0);
                item.setQuantity(Math.max(1, Math.min(Math.min(quantity, MAX_PER_ITEM), stock)));
            }
            cart.touch();
        }));
    }

    @Transactional
    public void remove(Long userId, String productId) {
        setQuantity(userId, productId, 0);
    }
}
