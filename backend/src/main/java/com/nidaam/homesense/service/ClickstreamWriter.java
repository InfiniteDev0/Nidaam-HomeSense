package com.nidaam.homesense.service;

import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.repository.CatalogRepositories;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Stores analytics events without making the shopper wait. A lost event is only logged. */
@Component
public class ClickstreamWriter {

    private static final Logger log = LoggerFactory.getLogger(ClickstreamWriter.class);

    private final CatalogRepositories.Clickstream events;

    public ClickstreamWriter(CatalogRepositories.Clickstream events) {
        this.events = events;
    }

    @Async
    public void save(ClickstreamEvent event) {
        try {
            events.save(event);
        } catch (DataAccessException e) {
            log.warn("Could not store clickstream event {}: {}", event.getEventType(), e.getMessage());
        }
    }
}
