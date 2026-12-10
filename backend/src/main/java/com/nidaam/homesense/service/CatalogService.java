package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.document.Category;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.repository.CatalogRepositories;
import org.bson.Document;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class CatalogService {

    public static final int PAGE_SIZE = 12;

    private final CatalogRepositories.Products products;
    private final CatalogRepositories.Categories categories;
    private final MongoTemplate mongo;

    public CatalogService(CatalogRepositories.Products products, CatalogRepositories.Categories categories, MongoTemplate mongo) {
        this.products = products;
        this.categories = categories;
        this.mongo = mongo;
    }

    @Cacheable("categories")
    public List<Category> categories() {
        return categories.findAllByOrderBySortOrderAsc();
    }

    @Cacheable("catalogTags")
    public List<String> popularTags() {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("active").is(true)),
                Aggregation.unwind("tags"),
                Aggregation.group("tags").count().as("uses"),
                Aggregation.sort(Sort.Direction.DESC, "uses"),
                Aggregation.limit(14));
        return mongo.aggregate(aggregation, "products", Document.class).getMappedResults().stream()
                .map(row -> row.getString("_id")).toList();
    }

    public Optional<Product> findActive(String id) {
        return products.findById(id).filter(Product::isActive);
    }

    public List<Product> bestSellers() {
        return products.findTop12ByActiveTrueAndStockGreaterThanOrderBySoldCountDesc(0);
    }

    public List<Product> bestSellersIn(List<String> preferredCategories) {
        return preferredCategories.isEmpty() ? bestSellers()
                : products.findTop12ByActiveTrueAndStockGreaterThanAndCategoryInOrderBySoldCountDesc(0, preferredCategories);
    }

    public List<Product> sameCategory(Product product) {
        return products.findTop8ByActiveTrueAndStockGreaterThanAndCategoryAndIdNotOrderBySoldCountDesc(0, product.getCategory(), product.getId());
    }

    public Page<Product> search(Views.CatalogFilter filter) {
        Pageable pageable = PageRequest.of(Math.max(filter.page(), 0), PAGE_SIZE);
        Criteria criteria = filterCriteria(filter);
        if (!StringUtils.hasText(filter.q())) {
            return run(new Query(criteria), pageable, filter.sort(), false);
        }
        TextCriteria text = TextCriteria.forDefaultLanguage().matching(filter.q().trim());
        Page<Product> matches = run(TextQuery.queryText(text).addCriteria(criteria), pageable, filter.sort(), true);
        if (matches.getTotalElements() > 0) {
            return matches;
        }
        // The text index matches whole words, so "sof" also needs a partial-name search.
        Criteria partial = filterCriteria(filter).and("name").regex(Pattern.quote(filter.q().trim()), "i");
        return run(new Query(partial), pageable, filter.sort(), false);
    }

    private Criteria filterCriteria(Views.CatalogFilter filter) {
        Criteria criteria = Criteria.where("active").is(true);
        if (StringUtils.hasText(filter.category())) {
            criteria.and("category").is(filter.category());
        }
        if (StringUtils.hasText(filter.type())) {
            criteria.and("type").is(filter.type());
        }
        if (filter.minPrice() != null || filter.maxPrice() != null) {
            Criteria price = criteria.and("price");
            if (filter.minPrice() != null) {
                price.gte(filter.minPrice());
            }
            if (filter.maxPrice() != null) {
                price.lte(filter.maxPrice());
            }
        }
        if (filter.tags() != null && !filter.tags().isEmpty()) {
            criteria.and("tags").in(filter.tags());
        }
        return criteria;
    }

    private Page<Product> run(Query query, Pageable pageable, String sort, boolean textSearch) {
        long total = mongo.count(Query.of(query).limit(-1).skip(-1), Product.class);
        Sort order = sortFor(sort);
        if (order != null) {
            query.with(order);
        } else if (textSearch) {
            ((TextQuery) query).sortByScore();
        } else {
            query.with(Sort.by(Sort.Direction.DESC, "soldCount"));
        }
        List<Product> rows = mongo.find(query.with(pageable), Product.class);
        return new PageImpl<>(new ArrayList<>(rows), pageable, total);
    }

    private static Sort sortFor(String sort) {
        if (sort == null) {
            return null;
        }
        return switch (sort) {
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "price");
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "price");
            case "rating" -> Sort.by(Sort.Direction.DESC, "ratingAvg", "ratingCount");
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            default -> null;
        };
    }
}
