package com.civicvote.result.client;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Election status plus candidate names (code -> name) from the Election Service. */
public final class ElectionInfo {

    private final String status;
    private final Map<String, String> candidateNames;

    public ElectionInfo(String status, Map<String, String> candidateNames) {
        this.status = status;
        this.candidateNames = Map.copyOf(candidateNames);
    }

    public String getStatus() {
        return status;
    }

    /** Candidate codes in alphabetical order. */
    public Set<String> candidateCodes() {
        return new TreeSet<>(candidateNames.keySet());
    }

    public String candidateName(String candidateCode) {
        return candidateNames.getOrDefault(candidateCode, candidateCode);
    }
}
