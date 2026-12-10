package com.nidaam.homesense.service;

/** Small User-Agent classifier; only broad device families are needed. */
public final class UserAgents {

    private UserAgents() {
    }

    public static String deviceType(String userAgent) {
        String ua = lower(userAgent);
        if (ua.contains("ipad") || ua.contains("tablet")) {
            return "Tablet";
        }
        return ua.contains("mobi") || ua.contains("iphone") || ua.contains("android") ? "Mobile" : "Desktop";
    }

    public static String browser(String userAgent) {
        String ua = lower(userAgent);
        if (ua.contains("edg/")) {
            return "Edge";
        }
        if (ua.contains("firefox")) {
            return "Firefox";
        }
        if (ua.contains("chrome")) {
            return "Chrome";
        }
        return ua.contains("safari") ? "Safari" : "Other";
    }

    public static String operatingSystem(String userAgent) {
        String ua = lower(userAgent);
        if (ua.contains("windows")) {
            return "Windows";
        }
        if (ua.contains("iphone") || ua.contains("ipad")) {
            return "iOS";
        }
        if (ua.contains("android")) {
            return "Android";
        }
        if (ua.contains("mac os")) {
            return "macOS";
        }
        return ua.contains("linux") ? "Linux" : "Other";
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase();
    }
}
