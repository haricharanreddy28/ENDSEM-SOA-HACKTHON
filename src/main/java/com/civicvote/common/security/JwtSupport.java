package com.civicvote.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * JWT signing-key and verification rules shared by the gateway and every
 * business service (HS256, issuer, audience, expiry, role and eligibility checks).
 */
public final class JwtSupport {

    public static final String TOKEN_ISSUER = "civicvote-auth";
    public static final String TOKEN_AUDIENCE = "civicvote-api";

    private JwtSupport() {
    }

    public static Key signingKey(String secret) {
        if (secret == null || secret.trim().isEmpty()
                || "your-secret-key-change-in-production-minimum-32-characters-required-here-for-hs256".equals(secret)) {
            throw new IllegalArgumentException("A non-default JWT secret is required");
        }
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must contain at least 32 bytes");
        }
        return Keys.hmacShaKeyFor(secretBytes);
    }

    public static Claims parseToken(String token, String secret) {
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalArgumentException("JWT is required");
        }
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey(secret))
                .requireIssuer(TOKEN_ISSUER)
                .requireAudience(TOKEN_AUDIENCE)
                .build()
                .parseClaimsJws(token)
                .getBody();
        String role = claims.get("role", String.class);
        if (claims.getSubject() == null || claims.getSubject().trim().isEmpty() || claims.getSubject().length() > 128
                || claims.getIssuedAt() == null || claims.getExpiration() == null
                || claims.getIssuedAt().after(new Date())
                || !claims.getExpiration().after(claims.getIssuedAt())
                || !"ADMIN".equals(role) && !"VOTER".equals(role)
                || "VOTER".equals(role) && !isValidEligibilityClaim(claims.get("eligibleElectionIds"))) {
            throw new IllegalArgumentException("JWT subject, issued-at and expiration claims are required");
        }
        return claims;
    }

    /** Verifies the token and converts its claims into the authenticated principal. */
    public static AuthenticatedUser authenticate(String token, String secret) {
        Claims claims = parseToken(token, secret);
        List<Long> eligible = new ArrayList<>();
        Object ids = claims.get("eligibleElectionIds");
        if (ids instanceof List<?>) {
            for (Object id : (List<?>) ids) {
                eligible.add(((Number) id).longValue());
            }
        }
        return new AuthenticatedUser(claims.getSubject(), claims.get("role", String.class), eligible, token,
                claims.getExpiration());
    }

    private static boolean isValidEligibilityClaim(Object value) {
        if (!(value instanceof List<?>)) return false;
        List<?> ids = (List<?>) value;
        if (ids.isEmpty()) return false;
        List<Long> seen = new ArrayList<>();
        for (Object id : ids) {
            if (!(id instanceof Number)) return false;
            try {
                long electionId = new BigDecimal(id.toString()).longValueExact();
                if (electionId <= 0 || seen.contains(electionId)) return false;
                seen.add(electionId);
            } catch (NumberFormatException | ArithmeticException e) {
                return false;
            }
        }
        return true;
    }
}
