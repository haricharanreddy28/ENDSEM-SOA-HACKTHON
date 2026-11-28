package com.civicvote.election.dto;

import com.civicvote.election.entity.Candidate;

public class CandidateResponse {

    private final Long candidateId;
    private final String candidateCode;
    private final String name;
    private final String party;

    public CandidateResponse(Long candidateId, String candidateCode, String name, String party) {
        this.candidateId = candidateId;
        this.candidateCode = candidateCode;
        this.name = name;
        this.party = party;
    }

    public static CandidateResponse from(Candidate candidate) {
        return new CandidateResponse(candidate.getCandidateId(), candidate.getCandidateCode(), candidate.getName(),
                candidate.getParty());
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public String getCandidateCode() {
        return candidateCode;
    }

    public String getName() {
        return name;
    }

    public String getParty() {
        return party;
    }
}
