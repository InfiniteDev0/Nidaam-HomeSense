package com.nidaam.homesense.web;

import com.nidaam.homesense.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;

/**
 * Who and what is behind a request. The storefront server forwards the shopper's browser
 * details in headers, because the browser itself never talks to this API.
 */
public final class Visitor {

    public static final String VISIT_HEADER = "X-Visit-Id";
    public static final String DEVICE_HEADER = "X-Device-Key";

    private Visitor() {
    }

    /** The signed-in customer's id, or null for guests and administrators browsing the store. */
    public static Long customerId(AuthUser user) {
        return user == null || user.isAdmin() ? null : user.id();
    }

    public static String visitId(HttpServletRequest request) {
        String visit = request.getHeader(VISIT_HEADER);
        return StringUtils.hasText(visit) ? visit.trim() : "direct";
    }

    public static String deviceKey(HttpServletRequest request) {
        String key = request.getHeader(DEVICE_HEADER);
        return StringUtils.hasText(key) ? key.trim() : null;
    }

    public static String userAgent(HttpServletRequest request) {
        return request.getHeader(HttpHeaders.USER_AGENT);
    }
}
