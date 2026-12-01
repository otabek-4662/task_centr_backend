package com.taskcenter.config;

import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.service.PlatformControlService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class PlatformTrafficConfig implements WebMvcConfigurer {
    private final PlatformControlService controls;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!"OPTIONS".equals(request.getMethod()) && controls.enabled(Key.MAINTENANCE)) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tizimda texnik ishlar ketmoqda");
                }
                return true;
            }
        }).addPathPatterns("/api/**").excludePathPatterns("/api/admin/**", "/api/auth/login", "/api/v1/auth/login");
    }
}
