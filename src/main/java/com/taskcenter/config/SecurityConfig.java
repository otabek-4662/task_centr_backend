package com.taskcenter.config;

import com.taskcenter.security.JwtAuthenticationFilter;
import com.taskcenter.security.RateLimitFilter;
import com.taskcenter.security.CustomAuthenticationEntryPoint;
import com.taskcenter.security.CustomAccessDeniedHandler;
import com.taskcenter.security.TelegramWebAppAuthFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.beans.factory.annotation.Value;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final TelegramWebAppAuthFilter telegramWebAppAuthFilter;
    private final RateLimitFilter rateLimitFilter;
    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final org.springframework.core.env.Environment environment;
    private final String customAllowedOrigins;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            TelegramWebAppAuthFilter telegramWebAppAuthFilter,
            RateLimitFilter rateLimitFilter,
            CustomAuthenticationEntryPoint customAuthenticationEntryPoint,
            CustomAccessDeniedHandler customAccessDeniedHandler,
            org.springframework.core.env.Environment environment,
            @Value("${app.cors.allowed-origins:${CORS_ALLOWED_ORIGINS:https://task-center-frontend.onrender.com}}") String customAllowedOrigins) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.telegramWebAppAuthFilter = telegramWebAppAuthFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.customAuthenticationEntryPoint = customAuthenticationEntryPoint;
        this.customAccessDeniedHandler = customAccessDeniedHandler;
        this.environment = environment;
        this.customAllowedOrigins = customAllowedOrigins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = new ArrayList<>();

        boolean isDev = environment != null && Arrays.asList(environment.getActiveProfiles()).contains("dev");

        // 1. Env / property dagi ruxsat etilgan originlar (vergul bilan ajratilgan)
        if (customAllowedOrigins != null && !customAllowedOrigins.isBlank()) {
            for (String origin : customAllowedOrigins.split(",")) {
                String trimmed = origin.trim();
                if (!trimmed.isEmpty()) {
                    if (trimmed.endsWith("/")) {
                        trimmed = trimmed.substring(0, trimmed.length() - 1);
                    }
                    if (!origins.contains(trimmed)) {
                        origins.add(trimmed);
                    }
                }
            }
        }

        // Dev profilida agar origin ko'rsatilmagan bo'lsa, http://localhost:5173 default qilinadi
        if (origins.isEmpty() && isDev) {
            origins.add("http://localhost:5173");
        }

        if (!origins.isEmpty()) {
            config.setAllowedOriginPatterns(origins);
        } else {
            config.setAllowedOriginPatterns(Collections.emptyList());
        }

        // 2. Metodlar: GET, POST, PUT, PATCH, DELETE, OPTIONS
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

        // 2. Headerlar: Authorization, Content-Type, X-Telegram-Init-Data
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Telegram-Init-Data"));
        config.setExposedHeaders(List.of("Retry-After", "Authorization"));

        // 3. allowCredentials faqat kerak bo'lsa yoq; "*" va credentials birga ishlatilmasin
        boolean hasWildcard = origins.stream().anyMatch("*"::equals);
        if (!origins.isEmpty() && !hasWildcard) {
            config.setAllowCredentials(true);
        } else {
            config.setAllowCredentials(false);
        }

        config.setMaxAge(3600L); // Preflight keshini 1 soatga saqlash (OPTIONS so'rovlarini kamaytiradi)
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    @org.springframework.core.annotation.Order(0)
    public SecurityFilterChain arcadeCollectionFilterChain(HttpSecurity http) throws Exception {
        Set<String> gamePaths;
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("arcade-collection-paths.txt").getInputStream(), StandardCharsets.UTF_8))) {
            gamePaths = reader.lines().map(path -> "/app/arcade/collection/" + path)
                    .collect(Collectors.toUnmodifiableSet());
        }

        // Game frames have opaque origins. Only their explicitly listed static files
        // need cross-origin access for modules, textures, fonts and WebAssembly.
        var gameCors = new CorsConfiguration();
        gameCors.setAllowedOrigins(List.of("null"));
        gameCors.setAllowedMethods(List.of("GET", "HEAD"));
        var gameCorsSource = new UrlBasedCorsConfigurationSource();
        gameCorsSource.registerCorsConfiguration("/app/arcade/collection/**", gameCors);

        http
            .securityMatcher(request -> gamePaths.contains(
                    request.getRequestURI().substring(request.getContextPath().length())))
            .cors(cors -> cors.configurationSource(gameCorsSource))
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                    "default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; " +
                    "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; " +
                    "font-src 'self'; media-src 'self'; connect-src 'self' blob:; worker-src blob:; " +
                    "base-uri 'none'; form-action 'none'; " +
                    "frame-ancestors 'self' https://web.telegram.org https://*.telegram.org https://telegram.org"
                ))
                .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .frameOptions(frame -> frame.disable())
            )
            .authorizeHttpRequests(authz -> authz
                .requestMatchers(HttpMethod.GET).permitAll()
                .requestMatchers(HttpMethod.HEAD).permitAll()
                .anyRequest().denyAll()
            );
        return http.build();
    }

    @Bean
    @org.springframework.core.annotation.Order(1)
    public SecurityFilterChain appFilterChain(HttpSecurity http) throws Exception {
        String[] frontendPaths = Stream.concat(
                Stream.of("/", "/auth/verify", "/app", "/app/", "/app/index.html",
                        "/app/telegram-return.html", "/app/telegram-return.js",
                        "/auth/telegram-android", "/auth/telegram-android/return"),
                WebMvcConfig.ROOT_ASSET_PATHS.stream().flatMap(path -> Stream.of(path, "/app" + path))
        ).toArray(String[]::new);

        http
            .securityMatcher(frontendPaths)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                    "default-src 'self'; " +
                    "script-src 'self' https://telegram.org https://cdn.jsdelivr.net; " +
                    "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; " +
                    "font-src 'self' https://fonts.gstatic.com data:; " +
                    "img-src 'self' data: https:; " +
                    "connect-src 'self' ws: wss: http: https:; " +
                    "frame-ancestors 'self' https://web.telegram.org https://*.telegram.org https://telegram.org"
                ))
                .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .frameOptions(frame -> frame.disable())
            )
            .authorizeHttpRequests(authz -> authz
                .requestMatchers(HttpMethod.GET, frontendPaths).permitAll()
                .requestMatchers(HttpMethod.HEAD, frontendPaths).permitAll()
                .anyRequest().denyAll()
            );
        return http.build();
    }

    @Bean
    @org.springframework.core.annotation.Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        List<String> activeProfiles = environment != null ? Arrays.asList(environment.getActiveProfiles()) : Collections.emptyList();
        boolean isProd = activeProfiles.contains("prod");

        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(customAuthenticationEntryPoint)
                .accessDeniedHandler(customAccessDeniedHandler)
            )
            .authorizeHttpRequests(authz -> {
                // Public endpoints
                authz
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    // Android verifies the owner-signed app through this exact public HTTPS resource.
                    .requestMatchers(HttpMethod.GET, "/.well-known/assetlinks.json").permitAll()
                    .requestMatchers(HttpMethod.HEAD, "/.well-known/assetlinks.json").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/**", "/api/auth/**", "/api/webhooks/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v2/auth/gmail/login", "/api/v2/auth/gmail/reset",
                            "/api/v2/auth/gmail/login/*/verify", "/api/v2/auth/gmail/login/*/complete",
                            "/api/v2/auth/gmail/reset/*/verify", "/api/v2/auth/gmail/reset/*/complete").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v2/auth/telegram/authorize", "/api/v2/auth/telegram/callback", "/api/v2/auth/telegram/options").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v2/auth/telegram/mini-app", "/api/v2/auth/telegram/select",
                            "/api/v2/auth/telegram/android/exchange", "/api/v2/auth/telegram/android/attempts",
                            "/api/v2/auth/telegram/android/redeem", "/api/v2/auth/telegram/android/cancel",
                            "/api/v2/auth/telegram/select-login", "/api/v2/auth/login/*/send",
                            "/api/v2/auth/login/*/verify").permitAll()
                    // Channel endpoints verify the scoped bearer in AuthService without granting application authentication.
                    .requestMatchers(HttpMethod.POST, "/api/v2/auth/register", "/api/v2/auth/login",
                            "/api/v2/auth/register/gmail", "/api/v2/auth/register/gmail/*/verify",
                            "/api/v2/auth/channel/gmail", "/api/v2/auth/channel/gmail/*/verify",
                            "/api/v2/auth/channel/telegram/bot", "/api/v2/auth/channel/telegram/mini-app").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v2/auth/telegram/accounts").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/invitations/me").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/v1/config/public", "/favicon.ico", "/api/invitations/*", "/api/calendar/feed/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/admin", "/admin/", "/admin/index.html", "/admin/panel.js", "/admin/panel.css").permitAll()
                    .requestMatchers("/favicon.ico", "/ws/**").permitAll();

                // Swagger UI va OpenAPI hujjatlari agar yoqilgan bo'lsa ochiq bo'ladi (default true)
                boolean swaggerEnabled = environment == null
                        || Boolean.parseBoolean(environment.getProperty("springdoc.swagger-ui.enabled", "true"));
                if (swaggerEnabled) {
                    authz.requestMatchers(
                        "/swagger-ui.html",
                        "/swagger",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/v3/api-docs",
                        "/swagger-resources/**",
                        "/webjars/**"
                    ).permitAll();
                }

                authz
                    .requestMatchers("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                    .requestMatchers("/actuator/metrics/**", "/actuator/prometheus").hasRole("ADMIN")
                    .requestMatchers("/api/admin/**").hasRole("SUPER_ADMIN")
                    // Admin only endpoints (workspaceId parametri berilmaganda faqat admin ko'ra oladi)
                    .requestMatchers(request -> "GET".equalsIgnoreCase(request.getMethod())
                            && ("/api/users".equals(request.getRequestURI()) || "/api/users".equals(request.getServletPath()))
                            && (request.getParameter("workspaceId") == null || request.getParameter("workspaceId").isBlank())).hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/users").hasAnyRole("USER", "ADMIN")
                    // Joriy foydalanuvchi o'z Telegram ulanishini uzishi mumkin (admin qoidasidan OLDIN turishi shart)
                    .requestMatchers(HttpMethod.DELETE, "/api/users/me/telegram").authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/users/me/telegram").authenticated()
                    .requestMatchers(HttpMethod.DELETE, "/api/users/**").hasRole("ADMIN")
                    // Workspace owner can do anything on their workspaces
                    .requestMatchers("/api/workspaces/**").hasAnyRole("USER", "ADMIN")
                    // Board, tasks, labels - requires authentication
                    .anyRequest().authenticated();
            });

        http.addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(telegramWebAppAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // These filters belong to the API chain. Boot must not also run them as servlet filters.
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration() {
        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(jwtAuthenticationFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<TelegramWebAppAuthFilter> telegramAuthFilterRegistration() {
        FilterRegistrationBean<TelegramWebAppAuthFilter> registration =
                new FilterRegistrationBean<>(telegramWebAppAuthFilter);
        registration.setEnabled(false);
        return registration;
    }
}
