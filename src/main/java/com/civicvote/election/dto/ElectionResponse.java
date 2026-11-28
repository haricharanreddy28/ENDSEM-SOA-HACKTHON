package com.civicvote.election.dto;

import com.civicvote.election.entity.Election;

import java.util.List;
import java.util.stream.Collectors;

public class ElectionResponse {

    private final Long electionId;
    private final String electionName;
    private final String electionDate;
    private final String status;
    private final List<CandidateResponse> candidates;

    public ElectionResponse(Long electionId, String electionName, String electionDate, String status,
                            List<CandidateResponse> candidates) {
        this.electionId = electionId;
        this.electionName = electionName;
        this.electionDate = electionDate;
        this.status = status;
        this.candidates = candidates;
    }

    public static ElectionResponse from(Election election) {
        return new ElectionResponse(election.getElectionId(), election.getElectionName(), election.getElectionDate(),
                election.getStatus(),
                election.getCandidates().stream().map(CandidateResponse::from).collect(Collectors.toList()));
    }

    public Long getElectionId() {
        return electionId;
    }

    public String getElectionName() {
        return electionName;
    }

    public String getElectionDate() {
        return electionDate;
    }

    public String getStatus() {
        return status;
    }

    public List<CandidateResponse> getCandidates() {
        return candidates;
    }
}
