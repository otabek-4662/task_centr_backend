package com.taskcenter.config;

import com.taskcenter.model.User;
import com.taskcenter.service.ChatAbuseLimits;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration @RequiredArgsConstructor
public class ChatRateLimitConfiguration implements WebMvcConfigurer {
    private final ChatAbuseLimits limits;
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler) {
                var auth=SecurityContextHolder.getContext().getAuthentication();
                if(auth!=null && auth.getPrincipal() instanceof User u)
                    limits.check(u.getId(),"GET".equals(req.getMethod())?ChatAbuseLimits.Kind.READ:ChatAbuseLimits.Kind.MUTATE);
                return true;
            }
        }).addPathPatterns("/api/chat/**","/api/admin/chat/**");
    }
}
