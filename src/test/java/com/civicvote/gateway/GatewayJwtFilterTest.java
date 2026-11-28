package com.civicvote.gateway;

import com.civicvote.common.security.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests the gateway's global JWT filter and its 401/503 error handling. */
class GatewayJwtFilterTest {

    private final JwtAuthenticationFilter filter = new ApiGatewayApplication().jwtGatewayFilter(TestTokens.SECRET);

    @Test
    void runsBeforeRoutingAndLoadBalancing() {
        // Load balancing (ReactiveLoadBalancerClientFilter) runs at order 10150;
        // authentication must come first so a down service never hides a 401.
        assertEquals(org.springframework.core.Ordered.HIGHEST_PRECEDENCE, filter.getOrder());
    }

    @Test
    void rejectsRequestWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/elections"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, recordingChain(forwarded)).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertFalse(forwarded.get());
    }

    @Test
    void rejectsInvalidToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/votes").header("Authorization", "Bearer not-a-jwt"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, recordingChain(forwarded)).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertFalse(forwarded.get());
    }

    @Test
    void forwardsRequestWithValidToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/results").header("Authorization", TestTokens.adminBearer()));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, recordingChain(forwarded)).block();

        assertTrue(forwarded.get());
    }

    @Test
    void loginAndHealthArePublic() {
        AtomicBoolean loginForwarded = new AtomicBoolean();
        AtomicBoolean healthForwarded = new AtomicBoolean();

        filter.filter(MockServerWebExchange.from(MockServerHttpRequest.post("/auth/login")), recordingChain(loginForwarded)).block();
        filter.filter(MockServerWebExchange.from(MockServerHttpRequest.get("/actuator/health")), recordingChain(healthForwarded)).block();

        assertTrue(loginForwarded.get());
        assertTrue(healthForwarded.get());
    }

    @Test
    void loginRequiresPost() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/auth/login"));

        filter.filter(exchange, recordingChain(new AtomicBoolean())).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void downstreamFailureBecomes503() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/votes").header("Authorization", TestTokens.adminBearer()));
        GatewayFilterChain failingChain = ex -> Mono.error(new IllegalStateException("voting-service has no instances"));

        filter.filter(exchange, failingChain).block();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
    }

    @Test
    void refusesToStartWithWeakSecret() {
        assertThrows(IllegalArgumentException.class, () -> new ApiGatewayApplication().jwtGatewayFilter("short"));
    }

    private GatewayFilterChain recordingChain(AtomicBoolean forwarded) {
        return exchange -> {
            forwarded.set(true);
            return Mono.empty();
        };
    }
}
