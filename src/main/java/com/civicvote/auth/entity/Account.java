package com.civicvote.auth.entity;

import javax.persistence.CollectionTable;
import javax.persistence.Column;
import javax.persistence.ElementCollection;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.OrderBy;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A login account (ADMIN or VOTER). A voter's eligible elections are a
 * one-to-many collection stored in the auth_account_elections table.
 */
@Entity
@Table(name = "auth_accounts")
public class Account {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_VOTER = "VOTER";

    @Id
    @Column(name = "account_id", length = 128)
    private String accountId;

    @Column(name = "password_hash", nullable = false, length = 256)
    private String passwordHash;

    @Column(name = "role", nullable = false, length = 16)
    private String role;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_account_elections", joinColumns = @JoinColumn(name = "account_id"))
    @Column(name = "election_id", nullable = false)
    @OrderBy
    private Set<Long> eligibleElectionIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
    }

    public Account(String accountId, String passwordHash, String role, Set<Long> eligibleElectionIds) {
        this.accountId = accountId;
        this.passwordHash = passwordHash;
        this.role = role;
        setEligibleElectionIds(eligibleElectionIds);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    public String getAccountId() {
        return accountId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Set<Long> getEligibleElectionIds() {
        return eligibleElectionIds;
    }

    public void setEligibleElectionIds(Set<Long> ids) {
        this.eligibleElectionIds.clear();
        if (ids != null) {
            this.eligibleElectionIds.addAll(ids);
        }
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Account{accountId='[PROTECTED]', role='" + role + "', enabled=" + enabled + '}';
    }
}
