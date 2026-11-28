package com.civicvote.election.dto;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;

/** Body of POST /elections. New elections always start as PENDING. */
public class ElectionCreateRequest {

    @NotBlank(message = "electionName is required")
    @Size(max = 200, message = "electionName must be at most 200 characters")
    private String electionName;

    @NotBlank(message = "electionDate is required")
    @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}", message = "electionDate must use the yyyy-MM-dd format")
    private String electionDate;

    @Pattern(regexp = "PENDING", message = "new elections start as PENDING; open them with PUT after adding candidates")
    private String status;

    @Size(max = 100, message = "at most 100 candidates")
    private List<@Valid CandidateRequest> candidates = new ArrayList<>();

    public ElectionCreateRequest() {
    }

    public ElectionCreateRequest(String electionName, String electionDate, List<CandidateRequest> candidates) {
        this.electionName = electionName;
        this.electionDate = electionDate;
        this.candidates = candidates;
    }

    public String getElectionName() {
        return electionName;
    }

    public void setElectionName(String electionName) {
        this.electionName = electionName;
    }

    public String getElectionDate() {
        return electionDate;
    }

    public void setElectionDate(String electionDate) {
        this.electionDate = electionDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<CandidateRequest> getCandidates() {
        return candidates;
    }

    public void setCandidates(List<CandidateRequest> candidates) {
        this.candidates = candidates == null ? new ArrayList<>() : candidates;
    }
}
