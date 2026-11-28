package com.civicvote.gateway;

import com.civicvote.common.security.JwtSupport;
import io.jsonwebtoken.JwtException;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * Verifies the bearer JWT on every routed request before any other gateway
 * filter runs (in particular before load balancing), so unauthenticated calls
 * get 401 even when the target service is down. Errors from downstream
 * routing (no instances, connection refused, timeouts) become a JSON 503.
 */
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final String secret;

    public JwtAuthenticationFilter(String secret) {
        JwtSupport.signingKey(secret);
        this.secret = secret;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        String method = exchange.getRequest().getMethodValue();
        if (("POST".equals(method) && "/auth/login".equals(path))
                || ("GET".equals(method) && path.startsWith("/actuator/health"))) {
            return forwardOrUnavailable(exchange, chain);
        }
        String authorization = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized");
        }
        try {
            JwtSupport.parseToken(authorization.substring(7), secret);
        } catch (JwtException | IllegalArgumentException e) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized");
        }
        return forwardOrUnavailable(exchange, chain);
    }

    private Mono<Void> forwardOrUnavailable(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange).onErrorResume(error -> {
            if (exchange.getResponse().isCommitted()) {
                return Mono.error(error);
            }
            return writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE, "Service temporarily unavailable");
        });
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = ("{\"timestamp\":\"" + java.time.Instant.now() + "\",\"status\":" + status.value()
                + ",\"error\":\"" + message + "\",\"path\":\"" + exchange.getRequest().getURI().getPath() + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(body);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
