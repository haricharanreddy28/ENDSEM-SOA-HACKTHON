package com.civicvote.common.security;

import io.jsonwebtoken.Jwts;

import java.time.Instant;
import java.util.Date;
import java.util.List;

/** Builds signed JWTs for tests, matching what the Auth Service issues. */
public final class TestTokens {

    public static final String SECRET = "test-jwt-secret-must-be-at-least-thirty-two-bytes";

    private TestTokens() {
    }

    public static String adminBearer() {
        return "Bearer " + token("admin-1", "ADMIN", null, Instant.now().plusSeconds(300));
    }

    public static String voterBearer(String voterId, Long... eligibleElectionIds) {
        return "Bearer " + token(voterId, "VOTER", List.of(eligibleElectionIds), Instant.now().plusSeconds(300));
    }

    public static AuthenticatedUser admin() {
        return JwtSupport.authenticate(adminBearer().substring(7), SECRET);
    }

    public static AuthenticatedUser voter(String voterId, Long... eligibleElectionIds) {
        return JwtSupport.authenticate(voterBearer(voterId, eligibleElectionIds).substring(7), SECRET);
    }

    public static String token(String subject, String role, List<Long> eligibleElectionIds, Instant expiration) {
        Instant issuedAt = expiration.isAfter(Instant.now()) ? Instant.now() : expiration.minusSeconds(60);
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .setIssuer(JwtSupport.TOKEN_ISSUER)
                .setAudience(JwtSupport.TOKEN_AUDIENCE)
                .setSubject(subject)
                .claim("role", role)
                .setIssuedAt(Date.from(issuedAt))
                .setExpiration(Date.from(expiration));
        if (eligibleElectionIds != null) {
            builder.claim("eligibleElectionIds", eligibleElectionIds);
        }
        return builder.signWith(JwtSupport.signingKey(SECRET)).compact();
    }
}
