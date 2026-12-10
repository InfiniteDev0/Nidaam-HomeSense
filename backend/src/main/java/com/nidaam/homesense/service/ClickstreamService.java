package com.nidaam.homesense.service;

import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.web.Visitor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

/** Captures request details on the web thread and hands the write to a background thread. */
@Service
public class ClickstreamService {

    private final ClickstreamWriter writer;

    public ClickstreamService(ClickstreamWriter writer) {
        this.writer = writer;
    }

    public void record(ClickstreamEvent.Type type, Long userId, HttpServletRequest request, String productId, String category, String query) {
        String device = UserAgents.deviceType(Visitor.userAgent(request));
        writer.save(new ClickstreamEvent(userId, Visitor.visitId(request), type, productId, category, query, device));
    }
}
