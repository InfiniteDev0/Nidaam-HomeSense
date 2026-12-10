package com.nidaam.homesense.model.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

/** Fixed store taxonomy: a room and the product types inside it. */
@Document("categories")
public class Category {

    @Id
    private String id;
    private String name;
    private String blurb;
    private int sortOrder;
    private List<ProductType> types = new ArrayList<>();

    public record ProductType(String code, String name) {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBlurb() { return blurb; }
    public void setBlurb(String blurb) { this.blurb = blurb; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public List<ProductType> getTypes() { return types; }
    public void setTypes(List<ProductType> types) { this.types = types; }
}
