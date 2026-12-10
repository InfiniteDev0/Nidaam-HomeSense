package com.nidaam.homesense.service;

import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.WishlistItem;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Pieces a customer has saved for later. Hidden products drop out of the list but stay saved. */
@Service
public class WishlistService {

    private final CustomerRepositories.Wishlist wishlist;
    private final CatalogRepositories.Products products;

    public WishlistService(CustomerRepositories.Wishlist wishlist, CatalogRepositories.Products products) {
        this.wishlist = wishlist;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<Product> products(Long userId) {
        List<String> ids = wishlist.findByUserIdOrderByAddedAtDesc(userId).stream().map(WishlistItem::getProductId).toList();
        Map<String, Product> byId = products.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(product -> product != null && product.isActive()).toList();
    }

    @Transactional(readOnly = true)
    public boolean contains(Long userId, String productId) {
        return userId != null && wishlist.existsByUserIdAndProductId(userId, productId);
    }

    @Transactional(readOnly = true)
    public long count(Long userId) {
        return wishlist.countByUserId(userId);
    }

    /** Returns the product when it was newly saved, or empty if it was already saved or cannot be. */
    @Transactional
    public Optional<Product> add(Long userId, String productId) {
        Optional<Product> product = products.findById(productId).filter(Product::isActive);
        if (product.isEmpty() || wishlist.existsByUserIdAndProductId(userId, productId)) {
            return Optional.empty();
        }
        wishlist.save(new WishlistItem(userId, productId));
        return product;
    }

    @Transactional
    public boolean remove(Long userId, String productId) {
        WishlistItem.Key key = new WishlistItem.Key(userId, productId);
        if (!wishlist.existsById(key)) {
            return false;
        }
        wishlist.deleteById(key);
        return true;
    }
}
