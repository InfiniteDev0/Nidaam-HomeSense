package com.nidaam.homesense.repository;

import com.nidaam.homesense.model.document.Category;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.document.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/** Spring Data repositories for MongoDB collections. */
public final class CatalogRepositories {

    private CatalogRepositories() {
    }

    public interface Products extends MongoRepository<Product, String> {
        List<Product> findTop12ByActiveTrueAndStockGreaterThanOrderBySoldCountDesc(int stock);

        List<Product> findTop12ByActiveTrueAndStockGreaterThanAndCategoryInOrderBySoldCountDesc(int stock, List<String> categories);

        List<Product> findTop8ByActiveTrueAndStockGreaterThanAndCategoryAndIdNotOrderBySoldCountDesc(int stock, String category, String id);
    }

    public interface Categories extends MongoRepository<Category, String> {
        List<Category> findAllByOrderBySortOrderAsc();
    }

    public interface Reviews extends MongoRepository<Review, String> {
        Page<Review> findByProductIdOrderByCreatedAtDesc(String productId, Pageable pageable);

        List<Review> findByProductId(String productId);

        boolean existsByProductIdAndUserId(String productId, Long userId);
    }

    public interface Clickstream extends MongoRepository<ClickstreamEvent, String> {
    }
}
