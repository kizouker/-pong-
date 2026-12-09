package com.pong.engine.ws;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final PongWebSocketHandler pongWebSocketHandler;

    public WebSocketConfig(PongWebSocketHandler pongWebSocketHandler) {
        this.pongWebSocketHandler = pongWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(pongWebSocketHandler, "/ws/game", "/ws/game/**")
                .setAllowedOriginPatterns("*");
    }
}
