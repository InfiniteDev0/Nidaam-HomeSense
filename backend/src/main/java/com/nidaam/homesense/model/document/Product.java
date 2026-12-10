package com.nidaam.homesense.model.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Catalogue item stored in MongoDB. */
@Document("products")
public class Product {

    @Id
    private String id;
    private String name;
    private String category;
    private String categoryName;
    private String type;
    private String typeName;
    private String style;
    private String collection;
    private String material;
    private String colorName;
    private String artMain;
    private String artAccent;
    private String description;
    private List<String> tags = new ArrayList<>();
    /** Photo file names in the photos folder, cover first. Empty = the shop draws the product. */
    private List<String> photos = new ArrayList<>();
    private double price;
    private int stock;
    private int lowStockThreshold = 5;
    private Map<String, String> specs = new LinkedHashMap<>();
    private double ratingAvg;
    private int ratingCount;
    private int soldCount;
    private boolean active = true;
    private Instant createdAt;
    private Instant updatedAt;

    public BigDecimal priceAsDecimal() {
        return BigDecimal.valueOf(price);
    }

    public String getStockStatus() {
        if (stock <= 0) {
            return "OUT";
        }
        return stock <= lowStockThreshold ? "LOW" : "IN";
    }

    public String getStockLabel() {
        return switch (getStockStatus()) {
            case "OUT" -> "Out of stock";
            case "LOW" -> "Only " + stock + " left";
            default -> "In stock";
        };
    }

    /** Nearest half star as a whole number from 0 to 50, used to select the star rating style. */
    public int getStarClass() {
        return (int) (Math.round(ratingAvg * 2) * 5);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTypeName() { return typeName; }
    public void setTypeName(String typeName) { this.typeName = typeName; }
    public String getStyle() { return style; }
    public void setStyle(String style) { this.style = style; }
    public String getCollection() { return collection; }
    public void setCollection(String collection) { this.collection = collection; }
    public String getMaterial() { return material; }
    public void setMaterial(String material) { this.material = material; }
    public String getColorName() { return colorName; }
    public void setColorName(String colorName) { this.colorName = colorName; }
    public String getArtMain() { return artMain; }
    public void setArtMain(String artMain) { this.artMain = artMain; }
    public String getArtAccent() { return artAccent; }
    public void setArtAccent(String artAccent) { this.artAccent = artAccent; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public List<String> getPhotos() { return photos; }
    public void setPhotos(List<String> photos) { this.photos = photos == null ? new ArrayList<>() : photos; }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int value) { this.lowStockThreshold = value; }
    public Map<String, String> getSpecs() { return specs; }
    public void setSpecs(Map<String, String> specs) { this.specs = specs; }
    public double getRatingAvg() { return ratingAvg; }
    public void setRatingAvg(double ratingAvg) { this.ratingAvg = ratingAvg; }
    public int getRatingCount() { return ratingCount; }
    public void setRatingCount(int ratingCount) { this.ratingCount = ratingCount; }
    public int getSoldCount() { return soldCount; }
    public void setSoldCount(int soldCount) { this.soldCount = soldCount; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
