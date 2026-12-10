package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.model.document.Category;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.repository.CatalogRepositories;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Administrator catalogue management. */
@Service
public class InventoryService {

    private static final int PAGE_SIZE = 20;

    public record TypeOption(String code, String label, String categoryId, String categoryName, String typeName) {
    }

    private final CatalogRepositories.Products products;
    private final CatalogService catalog;
    private final MongoTemplate mongo;
    private final SecureRandom random = new SecureRandom();

    public InventoryService(CatalogRepositories.Products products, CatalogService catalog, MongoTemplate mongo) {
        this.products = products;
        this.catalog = catalog;
        this.mongo = mongo;
    }

    public List<TypeOption> typeOptions() {
        return catalog.categories().stream().flatMap(category -> category.getTypes().stream().map(type -> new TypeOption(type.code(),
                category.getName() + " / " + type.name(), category.getId(), category.getName(), type.name()))).toList();
    }

    public Page<Product> list(String search, String category, boolean lowStockOnly, int page) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE);
        Criteria criteria = new Criteria();
        if (StringUtils.hasText(search)) {
            String pattern = Pattern.quote(search.trim());
            criteria.orOperator(Criteria.where("name").regex(pattern, "i"), Criteria.where("_id").regex(pattern, "i"));
        }
        if (StringUtils.hasText(category)) {
            criteria.and("category").is(category);
        }
        if (lowStockOnly) {
            criteria.andOperator(Criteria.where("$expr").is(new org.bson.Document("$lte", List.of("$stock", "$lowStockThreshold"))));
        }
        Query query = new Query(criteria);
        long total = mongo.count(query, Product.class);
        List<Product> rows = mongo.find(query.with(Sort.by("category", "type", "name")).with(pageable), Product.class);
        return new PageImpl<>(rows, pageable, total);
    }

    public Optional<Product> find(String id) {
        return products.findById(id);
    }

    public Forms.ProductForm toForm(Product product) {
        Forms.ProductForm form = new Forms.ProductForm();
        form.setName(product.getName());
        form.setTypeCode(product.getType());
        form.setStyle(product.getStyle());
        form.setMaterial(product.getMaterial());
        form.setColorName(product.getColorName());
        form.setArtMain("#" + product.getArtMain());
        form.setArtAccent("#" + product.getArtAccent());
        form.setDescription(product.getDescription());
        form.setTags(String.join(", ", product.getTags()));
        form.setPrice(product.getPrice());
        form.setStock(product.getStock());
        form.setLowStockThreshold(product.getLowStockThreshold());
        StringBuilder specs = new StringBuilder();
        product.getSpecs().forEach((key, value) -> specs.append(key).append(": ").append(value).append('\n'));
        form.setSpecs(specs.toString().trim());
        form.setActive(product.isActive());
        return form;
    }

    @CacheEvict(cacheNames = {"catalogTags", "dashboard"}, allEntries = true)
    public Product create(Forms.ProductForm form) {
        Product product = new Product();
        apply(product, form);
        product.setId(newId(form.getTypeCode()));
        product.setCreatedAt(Instant.now());
        return products.insert(product);
    }

    @CacheEvict(cacheNames = {"catalogTags", "dashboard"}, allEntries = true)
    public void update(String id, Forms.ProductForm form) {
        Product product = products.findById(id).orElseThrow();
        apply(product, form);
        products.save(product);
    }

    /** Sets an absolute stock level, for example after a stock count. */
    public void setStock(String id, int stock) {
        Update update = new Update().set("stock", Math.max(stock, 0)).set("updatedAt", Instant.now());
        mongo.updateFirst(Query.query(Criteria.where("_id").is(id)), update, Product.class);
    }

    private void apply(Product product, Forms.ProductForm form) {
        TypeOption type = typeOptions().stream().filter(option -> option.code().equals(form.getTypeCode())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown product type"));
        product.setName(form.getName().trim());
        product.setCategory(type.categoryId());
        product.setCategoryName(type.categoryName());
        product.setType(type.code());
        product.setTypeName(type.typeName());
        product.setStyle(trim(form.getStyle()));
        product.setMaterial(trim(form.getMaterial()));
        product.setColorName(trim(form.getColorName()));
        product.setArtMain(form.getArtMain().substring(1).toUpperCase(Locale.ROOT));
        product.setArtAccent(form.getArtAccent().substring(1).toUpperCase(Locale.ROOT));
        product.setDescription(trim(form.getDescription()));
        product.setTags(parseTags(form.getTags()));
        product.setPrice(form.getPrice());
        product.setStock(form.getStock());
        product.setLowStockThreshold(form.getLowStockThreshold());
        product.setSpecs(parseSpecs(form.getSpecs()));
        product.setActive(form.isActive());
        product.setUpdatedAt(Instant.now());
    }

    static List<String> parseTags(String tags) {
        if (!StringUtils.hasText(tags)) {
            return List.of();
        }
        return Arrays.stream(tags.split(",")).map(tag -> tag.trim().toLowerCase(Locale.ROOT).replace(' ', '-')).filter(StringUtils::hasText).distinct().toList();
    }

    /** Reads "Name: value" lines. MongoDB field names cannot contain dots. */
    static Map<String, String> parseSpecs(String specs) {
        Map<String, String> parsed = new LinkedHashMap<>();
        if (StringUtils.hasText(specs)) {
            for (String line : specs.split("\\R")) {
                int colon = line.indexOf(':');
                if (colon > 0 && colon < line.length() - 1) {
                    parsed.put(line.substring(0, colon).trim().replace(".", ""), line.substring(colon + 1).trim());
                }
            }
        }
        return parsed;
    }

    private String newId(String typeCode) {
        String prefix = typeCode.replace("-", "").toUpperCase(Locale.ROOT);
        prefix = prefix.substring(0, Math.min(3, prefix.length()));
        String id;
        do {
            id = "NH-" + prefix + "-" + (1000 + random.nextInt(9000));
        } while (products.existsById(id));
        return id;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public List<Category> categories() {
        return catalog.categories();
    }
}
