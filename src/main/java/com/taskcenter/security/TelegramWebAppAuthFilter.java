package com.taskcenter.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.AuthSessionService;
import java.util.UUID;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.service.PlatformControlService;
import com.taskcenter.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/**
 * Telegram Mini App (TMA) dan kelayotgan initData ma'lumotlarini
 * HMAC-SHA256 algoritmi orqali tekshirib, foydalanuvchini autentifikatsiya
 * qiluvchi Spring Security filtri.
 *
 * initData manbalari:
 * 1. "X-Telegram-Init-Data" sarlavhasi (Header)
 * 2. "Authorization: tma <initData>" sarlavhasi
 * 3. So'rov parametri: "?initData=..."
 */
@Component
public class TelegramWebAppAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TelegramWebAppAuthFilter.class);

    public static final String HEADER_INIT_DATA = "X-Telegram-Init-Data";
    public static final String AUTH_PREFIX_TMA = "tma ";
    public static final String ATTR_TELEGRAM_USER_ID = "telegram_user_id";
    public static final String ATTR_TELEGRAM_PARAMS = "telegram_params";

    private final TelegramInitDataValidator validator;
    private final UserRepository userRepository;
    private final AuthSessionService sessions;
    private final ObjectMapper objectMapper;
    private final PlatformControlService controls;

    @org.springframework.beans.factory.annotation.Autowired
    public TelegramWebAppAuthFilter(TelegramInitDataValidator validator, UserRepository userRepository,
                                    ObjectMapper objectMapper, PlatformControlService controls, AuthSessionService sessions) {
        this.validator = validator;
        this.userRepository = userRepository;
        this.sessions = sessions;
        this.objectMapper = objectMapper;
        this.controls = controls;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String initData = extractInitData(request);

        if (StringUtils.hasText(initData) && controls != null && !controls.enabled(Key.TELEGRAM)) {
            if (SecurityContextHolder.getContext().getAuthentication() != null) {
                filterChain.doFilter(request, response);
            } else {
                rejectUnauthorized(request, response, "Telegram autentifikatsiyasi vaqtincha o‘chirilgan");
            }
            return;
        }

        // Agar so'rovda Telegram initData berilmagan bo'lsa, keyingi filtrlarga (masalan, JWT ga) uzatamiz
        if (!StringUtils.hasText(initData)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Optional<Map<String, String>> validatedParamsOpt = validator.validate(initData);

            if (validatedParamsOpt.isEmpty()) {
                log.warn("Telegram WebApp initData HMAC-SHA256 tekshiruvidan o'tmadi yoki muddati tugagan: URI={}", request.getRequestURI());
                rejectUnauthorized(request, response, "Invalid or expired Telegram WebApp initData");
                return;
            }

            Map<String, String> params = validatedParamsOpt.get();
            String userJson = params.get("user");

            if (!StringUtils.hasText(userJson)) {
                log.warn("Telegram initData ichida user ma'lumotlari mavjud emas");
                rejectUnauthorized(request, response, "Telegram user data is missing in initData");
                return;
            }

            JsonNode userNode = objectMapper.readTree(userJson);
            if (!userNode.path("id").isIntegralNumber() || !userNode.path("id").canConvertToLong()
                    || userNode.path("id").longValue() <= 0 || userNode.path("is_bot").asBoolean()) {
                rejectUnauthorized(request, response, "Invalid Telegram user");
                return;
            }
            long telegramId = userNode.path("id").longValue();

            request.setAttribute(ATTR_TELEGRAM_USER_ID, telegramId);
            request.setAttribute(ATTR_TELEGRAM_PARAMS, params);

            // Agar allaqachon autentifikatsiya qilinmagan bo'lsa, bazadan userni topib SecurityContext ga joylaymiz
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                Optional<User> userOpt = userRepository.findByTelegramChatId(telegramId)
                        .filter(User::canAuthenticate).filter(user -> !user.needsVerifiedChannel());

                if (userOpt.isPresent()) {
                    User user = userOpt.get();
                    UUID id = sessions.telegramSession(user);
                    if (id == null || !sessions.active(user, id, true)
                            || String.valueOf(request.getHeader("Authorization")).startsWith("Bearer ")) {
                        rejectUnauthorized(request, response, "Telegram orqali qayta kiring va qurilmangizni tasdiqlang");
                        return;
                    }
                    request.setAttribute(AuthSessionService.CURRENT, id);
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            user, null, user.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    log.debug("Telegram WebApp orqali muvaffaqiyatli autentifikatsiya qilindi: user={}, telegramId={}",
                            user.getName(), telegramId);
                } else {
                    log.warn("Telegram ID ({}) ga bog'langan foydalanuvchi topilmadi", telegramId);
                    // Agar endpoint Telegram orqali login/link qilish uchun bo'lsa, davom etishga ruxsat berish mumkin,
                    // ammo himoyalangan resurslar uchun 401 qaytariladi
                    rejectUnauthorized(request, response, "Telegram hisob tizim foydalanuvchisiga ulanmagan");
                    return;
                }
            }

        } catch (Exception e) {
            rejectUnauthorized(request, response, "Telegram WebApp autentifikatsiya xatosi");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String extractInitData(HttpServletRequest request) {
        // 1. X-Telegram-Init-Data sarlavhasi
        String header = request.getHeader(HEADER_INIT_DATA);
        if (StringUtils.hasText(header)) {
            return header.trim();
        }

        // 2. Authorization: tma <initData>
        String authHeader = request.getHeader("Authorization");
        if (StringUtils.hasText(authHeader) && authHeader.toLowerCase().startsWith(AUTH_PREFIX_TMA)) {
            return authHeader.substring(AUTH_PREFIX_TMA.length()).trim();
        }

        // 3. So'rov parametri (query param)
        String param = request.getParameter("initData");
        if (StringUtils.hasText(param)) {
            return param.trim();
        }

        return null;
    }

    private void rejectUnauthorized(HttpServletRequest request, HttpServletResponse response, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        String path = request != null ? request.getRequestURI() : "";
        com.taskcenter.dto.ApiError body = com.taskcenter.dto.ApiError.builder()
                .timestamp(java.time.Instant.now())
                .status(HttpServletResponse.SC_UNAUTHORIZED)
                .error("UNAUTHORIZED")
                .message(message)
                .path(path)
                .code("UNAUTHORIZED")
                .errorCode("UNAUTHORIZED")
                .success(false)
                .build();
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
