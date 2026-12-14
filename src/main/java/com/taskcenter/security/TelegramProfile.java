package com.taskcenter.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Constructed only after Mini App HMAC, OIDC signature or private bot update verification. */
public record TelegramProfile(long id, String name, String username, String photo) {
    public TelegramProfile {
        if (id <= 0) throw invalid();
        name = clean(name);
        username = clean(username);
        if (photo != null && (!photo.startsWith("https://") || photo.length() > 2048)) photo = null;
    }

    public static TelegramProfile miniApp(TelegramInitDataValidator validator, ObjectMapper mapper, String raw) {
        var params = validator.validate(raw).orElseThrow(TelegramProfile::invalid);
        try {
            JsonNode user = mapper.readTree(params.get("user"));
            JsonNode id = user.path("id");
            if (!id.isIntegralNumber() || !id.canConvertToLong() || user.path("is_bot").asBoolean()) throw invalid();
            return new TelegramProfile(id.longValue(),
                    user.path("first_name").asText("") + " " + user.path("last_name").asText(""),
                    user.path("username").asText(null), user.path("photo_url").asText(null));
        } catch (Exception ignored) {
            throw invalid();
        }
    }

    private static String clean(String value) {
        if (value == null || value.isBlank()) return null;
        return value.strip().length() <= 255 ? value.strip() : null;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired initData");
    }
}
