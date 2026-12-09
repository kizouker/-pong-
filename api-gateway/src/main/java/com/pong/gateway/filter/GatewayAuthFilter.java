package com.pong.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Validates incoming mobile client requests and WebSocket upgrade handshakes.
 * Supports Bearer tokens or X-Player-Id headers (plus query params for WebSocket handshakes)
 * and forwards X-Authenticated-Player-Id to downstream services.
 */
@Component
public class GatewayAuthFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GatewayAuthFilter.class);

    private final boolean authEnabled;
    private final String sharedSecret;

    public GatewayAuthFilter(
            @Value("${gateway.auth.enabled:false}") boolean authEnabled,
            @Value("${gateway.auth.shared-secret:pong-dev-secret}") String sharedSecret) {
        this.authEnabled = authEnabled;
        this.sharedSecret = sharedSecret;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // Allow CORS preflight, health checks, and public leaderboard reads
        if (request.getMethod() == HttpMethod.OPTIONS
                || path.startsWith("/actuator")
                || (request.getMethod() == HttpMethod.GET && path.startsWith("/api/v1/scoreboard"))) {
            return chain.filter(exchange);
        }

        String playerId = resolvePlayerId(request);
        String token = resolveBearerToken(request);

        if (authEnabled) {
            if (!StringUtils.hasText(token) || !sharedSecret.equals(token)) {
                log.warn("Rejected unauthorized request to {} (missing or invalid token)", path);
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                return exchange.getResponse().setComplete();
            }
        }

        if (StringUtils.hasText(playerId)) {
            ServerHttpRequest mutated = request.mutate()
                    .header("X-Authenticated-Player-Id", playerId)
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        }

        return chain.filter(exchange);
    }

    private String resolvePlayerId(ServerHttpRequest request) {
        String headerPlayerId = request.getHeaders().getFirst("X-Player-Id");
        if (StringUtils.hasText(headerPlayerId)) {
            return headerPlayerId;
        }
        return request.getQueryParams().getFirst("playerId");
    }

    private String resolveBearerToken(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }
        return request.getQueryParams().getFirst("token");
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
