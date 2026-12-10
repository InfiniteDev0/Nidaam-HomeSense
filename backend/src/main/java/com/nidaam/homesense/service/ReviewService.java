package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.document.Review;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReviewService {

    public enum Eligibility { CAN_REVIEW, ALREADY_REVIEWED, NOT_PURCHASED }

    private final CatalogRepositories.Reviews reviews;
    private final CustomerRepositories.Orders orders;
    private final MongoTemplate mongo;

    public ReviewService(CatalogRepositories.Reviews reviews, CustomerRepositories.Orders orders, MongoTemplate mongo) {
        this.reviews = reviews;
        this.orders = orders;
        this.mongo = mongo;
    }

    public Page<Review> recent(String productId, int page) {
        return reviews.findByProductIdOrderByCreatedAtDesc(productId, PageRequest.of(page, 6));
    }

    public List<Views.RatingBar> ratingBars(String productId) {
        List<Review> all = reviews.findByProductId(productId);
        List<Views.RatingBar> bars = new ArrayList<>();
        for (int stars = 5; stars >= 1; stars--) {
            int target = stars;
            int count = (int) all.stream().filter(r -> r.getRating() == target).count();
            bars.add(new Views.RatingBar(stars, count, all.isEmpty() ? 0 : Math.round(100f * count / all.size())));
        }
        return bars;
    }

    public Eligibility eligibility(Long userId, String productId) {
        if (reviews.existsByProductIdAndUserId(productId, userId)) {
            return Eligibility.ALREADY_REVIEWED;
        }
        return orders.hasPurchased(userId, productId) ? Eligibility.CAN_REVIEW : Eligibility.NOT_PURCHASED;
    }

    /** Stores a verified-purchase review. Returns false if this customer may not review the item. */
    public boolean add(Long userId, String authorName, String productId, Forms.ReviewForm form) {
        if (eligibility(userId, productId) != Eligibility.CAN_REVIEW) {
            return false;
        }
        Review review = new Review();
        review.setProductId(productId);
        review.setUserId(userId);
        review.setAuthorName(authorName);
        review.setRating(form.getRating());
        review.setTitle(form.getTitle().trim());
        review.setBody(form.getBody().trim());
        review.setVerifiedPurchase(true);
        review.setCreatedAt(Instant.now());
        try {
            reviews.insert(review);
        } catch (DuplicateKeyException e) {
            return false;
        }
        refreshAggregates(productId);
        return true;
    }

    private void refreshAggregates(String productId) {
        List<Review> all = reviews.findByProductId(productId);
        double average = all.stream().mapToInt(Review::getRating).average().orElse(0);
        Update update = new Update().set("ratingAvg", Math.round(average * 100) / 100.0).set("ratingCount", all.size());
        mongo.updateFirst(Query.query(Criteria.where("_id").is(productId)), update, Product.class);
    }
}
