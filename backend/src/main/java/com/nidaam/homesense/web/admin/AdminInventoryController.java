package com.nidaam.homesense.web.admin;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.service.InventoryService;
import com.nidaam.homesense.service.PhotoLibrary;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/admin/products")
public class AdminInventoryController {

    public record Editable(Product product, Forms.ProductForm form) {
    }

    private final InventoryService inventory;
    private final PhotoLibrary photos;

    public AdminInventoryController(InventoryService inventory, PhotoLibrary photos) {
        this.inventory = inventory;
        this.photos = photos;
    }

    @GetMapping
    public Api.PageOf<Product> list(@RequestParam(required = false) String search, @RequestParam(required = false) String category,
                                    @RequestParam(defaultValue = "false") boolean lowStock, @RequestParam(defaultValue = "0") int page) {
        return Api.PageOf.of(inventory.list(search, category, lowStock, page));
    }

    @GetMapping("/types")
    public List<InventoryService.TypeOption> types() {
        return inventory.typeOptions();
    }

    @GetMapping("/{id}")
    public Editable product(@PathVariable String id) {
        Product product = inventory.find(id).orElseThrow(NoSuchElementException::new);
        return new Editable(product, inventory.toForm(product));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Product create(@Valid @RequestBody Forms.ProductForm form) {
        return inventory.create(form);
    }

    @PutMapping("/{id}")
    public Product update(@PathVariable String id, @Valid @RequestBody Forms.ProductForm form) {
        inventory.find(id).orElseThrow(NoSuchElementException::new);
        inventory.update(id, form);
        return inventory.find(id).orElseThrow();
    }

    /** Adds photos (form field "files"): JPG, PNG or WebP, up to 6 MB each and 6 per product. */
    @PostMapping(path = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Product addPhotos(@PathVariable String id, @RequestPart("files") List<MultipartFile> files) {
        return photos.add(id, files);
    }

    @DeleteMapping("/{id}/photos/{name}")
    public Product removePhoto(@PathVariable String id, @PathVariable String name) {
        return photos.remove(id, name);
    }

    @PutMapping("/{id}/photos/{name}/cover")
    public Product coverPhoto(@PathVariable String id, @PathVariable String name) {
        return photos.makeCover(id, name);
    }

    @PutMapping("/{id}/stock")
    public Product stock(@PathVariable String id, @RequestBody Api.StockChange change) {
        inventory.find(id).orElseThrow(NoSuchElementException::new);
        inventory.setStock(id, change.stock());
        return inventory.find(id).orElseThrow();
    }
}
