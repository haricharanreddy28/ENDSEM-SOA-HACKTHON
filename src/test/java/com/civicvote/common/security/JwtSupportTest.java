package com.civicvote.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static com.civicvote.common.security.TestTokens.SECRET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtSupportTest {

    @Test
    void acceptsSignedVoterTokenWithEligibilityClaims() {
        String token = TestTokens.token("voter-1", "VOTER", List.of(3L), Instant.now().plusSeconds(60));

        Claims claims = JwtSupport.parseToken(token, SECRET);

        assertEquals("voter-1", claims.getSubject());
        assertEquals("VOTER", claims.get("role", String.class));
    }

    @Test
    void acceptsSignedAdminTokenWithoutEligibilityClaims() {
        String token = TestTokens.token("admin-1", "ADMIN", null, Instant.now().plusSeconds(60));

        assertEquals("ADMIN", JwtSupport.parseToken(token, SECRET).get("role", String.class));
    }

    @Test
    void rejectsExpiredToken() {
        String token = TestTokens.token("voter-1", "VOTER", List.of(3L), Instant.now().minusSeconds(1));

        assertThrows(RuntimeException.class, () -> JwtSupport.parseToken(token, SECRET));
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String forged = Jwts.builder()
                .setIssuer(JwtSupport.TOKEN_ISSUER)
                .setAudience(JwtSupport.TOKEN_AUDIENCE)
                .setSubject("voter-1")
                .claim("role", "VOTER")
                .claim("eligibleElectionIds", List.of(3L))
                .setIssuedAt(Date.from(Instant.now()))
                .setExpiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(JwtSupport.signingKey("different-jwt-secret-must-be-at-least-32bytes"))
                .compact();

        assertThrows(RuntimeException.class, () -> JwtSupport.parseToken(forged, SECRET));
    }

    @Test
    void rejectsTokenWithWrongIssuer() {
        String token = Jwts.builder()
                .setIssuer("someone-else")
                .setAudience(JwtSupport.TOKEN_AUDIENCE)
                .setSubject("admin-1")
                .claim("role", "ADMIN")
                .setIssuedAt(Date.from(Instant.now()))
                .setExpiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(JwtSupport.signingKey(SECRET))
                .compact();

        assertThrows(RuntimeException.class, () -> JwtSupport.parseToken(token, SECRET));
    }

    @Test
    void rejectsUnsupportedRole() {
        String token = TestTokens.token("root", "SUPERUSER", null, Instant.now().plusSeconds(60));

        assertThrows(IllegalArgumentException.class, () -> JwtSupport.parseToken(token, SECRET));
    }

    @Test
    void rejectsVoterTokenWithoutEligibilityClaims() {
        String token = TestTokens.token("voter-1", "VOTER", null, Instant.now().plusSeconds(60));

        assertThrows(IllegalArgumentException.class, () -> JwtSupport.parseToken(token, SECRET));
    }

    @Test
    void rejectsVoterTokenWithNonPositiveElectionId() {
        String token = TestTokens.token("voter-1", "VOTER", List.of(0L), Instant.now().plusSeconds(60));

        assertThrows(IllegalArgumentException.class, () -> JwtSupport.parseToken(token, SECRET));
    }

    @Test
    void rejectsBlankToken() {
        assertThrows(IllegalArgumentException.class, () -> JwtSupport.parseToken(" ", SECRET));
    }

    @Test
    void rejectsShortOrDefaultSecrets() {
        assertThrows(IllegalArgumentException.class, () -> JwtSupport.signingKey("too-short"));
        assertThrows(IllegalArgumentException.class, () -> JwtSupport.signingKey(""));
        assertThrows(IllegalArgumentException.class, () -> JwtSupport.signingKey(
                "your-secret-key-change-in-production-minimum-32-characters-required-here-for-hs256"));
    }

    @Test
    void authenticateBuildsPrincipalFromClaims() {
        AuthenticatedUser voter = JwtSupport.authenticate(TestTokens.voterBearer("voter-1", 3L, 4L).substring(7), SECRET);

        assertEquals("voter-1", voter.getId());
        assertFalse(voter.isAdmin());
        assertTrue(voter.isEligibleFor(4L));
        assertFalse(voter.isEligibleFor(5L));
        assertNotNull(voter.getExpiresAt());
        assertTrue(JwtSupport.authenticate(TestTokens.adminBearer().substring(7), SECRET).isAdmin());
    }
}
