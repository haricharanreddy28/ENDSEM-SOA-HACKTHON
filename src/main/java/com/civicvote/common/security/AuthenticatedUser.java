package com.civicvote.common.security;

import java.util.Date;
import java.util.List;

/**
 * The caller identified by a verified JWT; available in controllers via
 * {@code @AuthenticationPrincipal AuthenticatedUser user}.
 */
public final class AuthenticatedUser {

    private final String id;
    private final String role;
    private final List<Long> eligibleElectionIds;
    private final String token;
    private final Date expiresAt;

    public AuthenticatedUser(String id, String role, List<Long> eligibleElectionIds, String token, Date expiresAt) {
        this.id = id;
        this.role = role;
        this.eligibleElectionIds = eligibleElectionIds == null ? List.of() : List.copyOf(eligibleElectionIds);
        this.token = token;
        this.expiresAt = expiresAt;
    }

    public String getId() {
        return id;
    }

    public String getRole() {
        return role;
    }

    public Date getExpiresAt() {
        return expiresAt;
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isEligibleFor(Long electionId) {
        return electionId != null && eligibleElectionIds.contains(electionId);
    }

    public List<Long> getEligibleElectionIds() {
        return eligibleElectionIds;
    }

    /** "Bearer ..." header value, forwarded on service-to-service calls. */
    public String bearerHeader() {
        return "Bearer " + token;
    }

    @Override
    public String toString() {
        return "AuthenticatedUser{id='" + id + "', role='" + role + "'}";
    }
}
