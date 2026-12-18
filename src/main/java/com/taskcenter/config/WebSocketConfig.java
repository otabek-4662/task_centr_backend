package com.taskcenter.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final String[] origins;
    private final WebSocketAuthInterceptor authInterceptor;
    private final WebSocketDeliveryGuard deliveryGuard;

    public WebSocketConfig(WebSocketAuthInterceptor authInterceptor, WebSocketDeliveryGuard deliveryGuard,
            @org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origins:}") String configured) {
        origins = java.util.stream.Stream.concat(java.util.stream.Stream.of(
                "https://task-center-frontend.onrender.com", "https://task-centr-backend.onrender.com",
                "https://web.telegram.org"), java.util.Arrays.stream(configured.split(",")))
                .map(String::trim).filter(o -> !o.isBlank() && !o.contains("*")).distinct().toArray(String[]::new);
        this.authInterceptor = authInterceptor;
        this.deliveryGuard = deliveryGuard;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // Backend'dan Frontend'ga xabar jo'natish uchun prefix (Topic/Queue)
        config.enableSimpleBroker("/topic", "/queue");
        
        // Frontend'dan Backend'ga keladigan xabarlar uchun prefix
        config.setApplicationDestinationPrefixes("/app");
        
        // Maxsus user larga xabar jo'natish uchun
        config.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.setErrorHandler(new StompClientErrorHandler());
        // Frontend ulanadigan endpoint: ws://server/ws
        // Native WebSocket (TMA va to'g'ridan-to'g'ri WebSocket mijozlari uchun)
        registry.addEndpoint("/ws")
                .setAllowedOrigins(origins);
        // SockJS fallback (eski brauzerlar va SockJS mijozlari uchun)
        registry.addEndpoint("/ws")
                .setAllowedOrigins(origins)
                .withSockJS();
    }
    
    @Override
    public void configureClientInboundChannel(org.springframework.messaging.simp.config.ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureClientOutboundChannel(org.springframework.messaging.simp.config.ChannelRegistration registration) {
        registration.interceptors(deliveryGuard);
    }
}
