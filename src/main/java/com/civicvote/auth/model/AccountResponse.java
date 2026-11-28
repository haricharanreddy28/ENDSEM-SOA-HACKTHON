package com.civicvote.auth.model;

import com.civicvote.auth.entity.Account;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Public view of an account; the password hash is never returned. */
public class AccountResponse {

    private final String voterId;
    private final String role;
    private final boolean enabled;
    private final List<Long> eligibleElectionIds;
    private final Instant createdAt;

    public AccountResponse(String voterId, String role, boolean enabled, List<Long> eligibleElectionIds, Instant createdAt) {
        this.voterId = voterId;
        this.role = role;
        this.enabled = enabled;
        this.eligibleElectionIds = eligibleElectionIds;
        this.createdAt = createdAt;
    }

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getAccountId(), account.getRole(), account.isEnabled(),
                new ArrayList<>(account.getEligibleElectionIds()), account.getCreatedAt());
    }

    public String getVoterId() {
        return voterId;
    }

    public String getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public List<Long> getEligibleElectionIds() {
        return eligibleElectionIds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
