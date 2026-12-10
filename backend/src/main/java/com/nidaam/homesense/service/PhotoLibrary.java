package com.nidaam.homesense.service;

import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.web.ApiProblem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Product photos, kept as files in the project's photos folder (homesense.photos.dir) and listed on
 * the product by file name, cover first. The folder doubles as the bulk drop folder: files named
 * after a product id (NH-SOF-0001.jpg, NH-SOF-0001-2.jpg) are linked by `python manage.py photos`
 * and by setup, so photos survive a database rebuild and travel with the submission.
 */
@Service
public class PhotoLibrary {

    public static final int MAX_PER_PRODUCT = 6;
    private static final long MAX_BYTES = 6L * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(PhotoLibrary.class);

    private final CatalogRepositories.Products products;
    private final Path folder;
    private final SecureRandom random = new SecureRandom();

    public PhotoLibrary(CatalogRepositories.Products products, @Value("${homesense.photos.dir:../photos}") String dir) {
        this.products = products;
        this.folder = Path.of(dir).toAbsolutePath().normalize();
    }

    public Product add(String productId, List<MultipartFile> files) {
        Product product = products.findById(productId).orElseThrow(NoSuchElementException::new);
        List<MultipartFile> chosen = files == null ? List.of() : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (chosen.isEmpty()) {
            throw ApiProblem.badRequest("Choose a photo first.");
        }
        if (product.getPhotos().size() + chosen.size() > MAX_PER_PRODUCT) {
            throw ApiProblem.badRequest("A product can show up to " + MAX_PER_PRODUCT + " photos.");
        }
        List<String> written = new ArrayList<>();
        try {
            Files.createDirectories(folder);
            for (MultipartFile file : chosen) {
                written.add(write(productId, file));
            }
        } catch (IOException | RuntimeException e) {
            written.forEach(this::delete);                       // nothing half-saved
            if (e instanceof ApiProblem problem) {
                throw problem;
            }
            throw new IllegalStateException("Could not save the photo", e);
        }
        product.getPhotos().addAll(written);
        return save(product);
    }

    public Product remove(String productId, String name) {
        Product product = products.findById(productId).orElseThrow(NoSuchElementException::new);
        if (!product.getPhotos().remove(name)) {
            throw ApiProblem.notFound("That photo is not on this product.");
        }
        delete(name);
        return save(product);
    }

    /** The first photo is the one on product cards and in the cart. */
    public Product makeCover(String productId, String name) {
        Product product = products.findById(productId).orElseThrow(NoSuchElementException::new);
        if (!product.getPhotos().remove(name)) {
            throw ApiProblem.notFound("That photo is not on this product.");
        }
        product.getPhotos().add(0, name);
        return save(product);
    }

    private String write(String productId, MultipartFile file) throws IOException {
        if (file.getSize() > MAX_BYTES) {
            throw ApiProblem.badRequest(file.getOriginalFilename() + " is larger than 6 MB.");
        }
        String extension;
        try (InputStream in = file.getInputStream()) {
            extension = extensionOf(in.readNBytes(12));
        }
        if (extension == null) {
            throw ApiProblem.badRequest(file.getOriginalFilename() + " is not a JPG, PNG or WebP image.");
        }
        byte[] tag = new byte[4];
        random.nextBytes(tag);
        String name = productId + "-" + HexFormat.of().formatHex(tag) + extension;
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, folder.resolve(name));
        }
        return name;
    }

    /** Reads the file's first bytes, so a renamed document is never stored as a photo. */
    static String extensionOf(byte[] head) {
        if (head.length >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (head.length >= 4 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
            return ".png";
        }
        if (head.length >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    private void delete(String name) {
        Path file = folder.resolve(name).normalize();
        if (!file.getParent().equals(folder)) {
            return;                                              // only plain file names inside the folder
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete photo {}: {}", file, e.getMessage());
        }
    }

    private Product save(Product product) {
        product.setUpdatedAt(Instant.now());
        return products.save(product);
    }
}
