package com.taskcenter.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:app-web-access;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "telegram.bot.enabled=false",
        "telegram.bot.token=${random.uuid}"
})
@ActiveProfiles({"test", "prod"})
class AppWebAccessTest {

    @Autowired
    private TestRestTemplate http;

    @BeforeEach
    void useNonRedirectingHttpClient() {
        http.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
    }

    @Test
    void rootRedirectsToApp() {
        ResponseEntity<String> response = http.getForEntity("/", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).isNotNull();
        assertThat(response.getHeaders().getLocation().getPath()).isEqualTo("/app/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/app", "/app/", "/app/index.html"})
    void appHtmlIsPublic(String path) {
        ResponseEntity<String> response = http.getForEntity(path, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isNotNull();
        assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.TEXT_HTML)).isTrue();
        assertThat(response.getBody()).contains("Choylashamiz", "id=\"home-view\"", "id=\"login-view\"",
                "data-action=\"home-auth\" data-mode=\"login\"", "data-action=\"home-auth\" data-mode=\"register\"",
                "data-action=\"home-pause\"", "data-method=\"password\"", "data-method=\"gmail\"",
                "href=\"/api/v2/auth/telegram/authorize\"");
        assertThat(response.getHeaders().getFirst("Content-Security-Policy")).contains("frame-ancestors 'self'");
        assertThat(response.getHeaders().getFirst("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/app/"})
    void frontendAssetsSupportAnonymousGetAndHead(String prefix) {
        assertAsset(prefix + "style.css?v=59", "text/css");
        assertAsset(prefix + "pixel/piyola.webp", "image/webp");
        assertAsset(prefix + "pixel/jersey.woff2", "font/woff2");
        assertAsset(prefix + "startup.js?v=3", "text/javascript", "application/javascript");
        assertAsset(prefix + "cosmic-cup.js?v=3", "text/javascript", "application/javascript");
        assertAsset(prefix + "app.js?v=70", "text/javascript", "application/javascript");
        assertAsset(prefix + "games.js?v=4", "text/javascript", "application/javascript");
        assertAsset(prefix + "ui-bind.js?v=65", "text/javascript", "application/javascript");
        assertAsset(prefix + "piyola-3d.png", "image/png");
        assertAsset(prefix + "choylashamiz-logo.png", "image/png");
        assertAsset(prefix + "home.css?v=5", "text/css");
        assertAsset(prefix + "home-orbit.js?v=1", "text/javascript", "application/javascript");
        assertAsset(prefix + "anime-timeline.js?v=1", "text/javascript", "application/javascript");
        assertAsset(prefix + "home-serif-italic.woff2", "font/woff2");
        assertAsset(prefix + "home-night.webp", "image/webp");
        assertAsset(prefix + "home-tea.webp", "image/webp");
        assertAsset(prefix + "access.css?v=2", "text/css");
        assertAsset(prefix + "piyola.webp", "image/webp");
        assertAsset(prefix + "piyola-sm.webp", "image/webp");
        assertAsset(prefix + "manrope.woff2", "font/woff2");
        assertAsset(prefix + "serif.woff2", "font/woff2");
    }

    @Test
    void androidReturnAssetsArePublicAndCannotBeWritten() {
        assertAsset("/app/telegram-return.html", "text/html");
        assertAsset("/app/telegram-return.js", "text/javascript", "application/javascript");
        ResponseEntity<String> page = http.getForEntity("/app/telegram-return.html", String.class);
        assertThat(page.getHeaders().getCacheControl()).contains("no-store");
        assertThat(page.getHeaders().getFirst("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(page.getHeaders().getFirst("Content-Security-Policy")).contains("script-src 'self'");
        assertThat(http.postForEntity("/app/telegram-return.html", null, String.class).getStatusCode())
                .isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    private void assertAsset(String path, String... mediaTypes) {
        ResponseEntity<byte[]> get = http.getForEntity(path, byte[].class);
        ResponseEntity<byte[]> head = http.exchange(path, HttpMethod.HEAD, HttpEntity.EMPTY, byte[].class);
        for (ResponseEntity<byte[]> response : List.of(get, head)) {
            assertThat(response.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
            MediaType contentType = response.getHeaders().getContentType();
            assertThat(contentType).as(path).isNotNull();
            assertThat(contentType.getType() + "/" + contentType.getSubtype()).as(path).isIn(mediaTypes);
            assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).as(path).isEqualTo("nosniff");
        }
        assertThat(get.getBody()).as(path).isNotEmpty();
        assertThat(head.getBody()).as(path).isNullOrEmpty();
    }

    @Test
    void invalidTelegramCredentialsAreIgnoredForPublicAssets() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Telegram-Init-Data", "hash=invalid");
        HttpEntity<Void> request = new HttpEntity<>(headers);

        for (String path : new String[]{"/style.css?v=46", "/app/style.css?v=46"}) {
            assertThat(http.exchange(path, HttpMethod.GET, request, byte[].class).getStatusCode())
                    .as(path).isEqualTo(HttpStatus.OK);
        }
        ResponseEntity<String> api = http.exchange("/api/me", HttpMethod.GET, request, String.class);
        assertThat(api.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(api.getBody()).contains("Invalid or expired Telegram WebApp initData");
    }

    @Test
    void protectedPathsAndAssetWritesRequireAuthorization() {
        assertThat(http.getForEntity("/api/workspaces", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(http.getForEntity("/api/workspaces/style.css", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        for (String path : new String[]{"/style.css", "/app/style.css"}) {
            assertThat(http.postForEntity(path, null, String.class).getStatusCode())
                    .as(path).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
        }
    }
}
