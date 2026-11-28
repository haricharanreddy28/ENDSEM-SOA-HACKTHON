package com.civicvote.voting.client;

import java.util.Set;

/** What the Voting Service needs to know about an election before accepting a vote. */
public final class ElectionSnapshot {

    private final String status;
    private final Set<String> candidateCodes;

    public ElectionSnapshot(String status, Set<String> candidateCodes) {
        this.status = status;
        this.candidateCodes = Set.copyOf(candidateCodes);
    }

    public String getStatus() {
        return status;
    }

    public boolean isOpen() {
        return "OPEN".equals(status);
    }

    public boolean hasCandidate(String candidateCode) {
        return candidateCodes.contains(candidateCode);
    }
}
