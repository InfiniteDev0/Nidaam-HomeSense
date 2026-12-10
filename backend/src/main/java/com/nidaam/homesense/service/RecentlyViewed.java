package com.nidaam.homesense.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** The products opened during one visit, newest first. Feeds the "similar items" shelf. */
@Component
public class RecentlyViewed {

    private static final int LIMIT = 8;

    private final Cache<String, List<String>> visits = Caffeine.newBuilder()
            .maximumSize(20_000)
            .expireAfterAccess(Duration.ofMinutes(45))
            .build();

    public List<String> get(String visitId) {
        List<String> stored = visits.getIfPresent(visitId);
        return stored == null ? List.of() : List.copyOf(stored);
    }

    public void add(String visitId, String productId) {
        visits.asMap().compute(visitId, (key, current) -> {
            List<String> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
            updated.remove(productId);
            updated.add(0, productId);
            return updated.size() > LIMIT ? new ArrayList<>(updated.subList(0, LIMIT)) : updated;
        });
    }
}
