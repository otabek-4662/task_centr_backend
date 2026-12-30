package uz.choylashamiz.app;

import java.net.URI;

final class AppPolicy {
    private AppPolicy() {}
    static boolean local(String url, boolean main) {
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || !"localhost".equals(uri.getRawAuthority())) return false;
            String path = uri.getRawPath();
            if ("/".equals(path)) return uri.getRawQuery() == null;
            return !main && path != null && path.matches("/app/[a-zA-Z0-9_./-]+")
                    && !path.contains("..") && !path.contains("//");
        } catch (IllegalArgumentException e) { return false; }
    }

    static boolean external(String url) {
        try {
            if (url == null || url.length() > 3072) return false;
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme())) return false;
            String host = uri.getRawAuthority();
            if ("t.me".equals(host) || "calendar.google.com".equals(host)) return true;
            return "task-centr-backend.onrender.com".equals(host)
                    && "/api/v2/auth/telegram/authorize".equals(uri.getRawPath())
                    && uri.getRawFragment() == null && (uri.getRawQuery() == null ||
                    uri.getRawQuery().matches("android_challenge=[A-Za-z0-9_-]{43}") ||
                    uri.getRawQuery().matches("android_attempt=[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}"));
        } catch (IllegalArgumentException e) { return false; }
    }
}
