package com.civicvote.election.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** Body for adding or updating a candidate. */
public class CandidateRequest {

    @NotBlank(message = "candidateCode is required")
    @Pattern(regexp = "[A-Za-z0-9_-]{1,64}", message = "candidateCode may only contain letters, digits, _ and - (max 64)")
    private String candidateCode;

    @NotBlank(message = "name is required")
    @Size(max = 200, message = "name must be at most 200 characters")
    private String name;

    @Size(max = 100, message = "party must be at most 100 characters")
    private String party;

    public CandidateRequest() {
    }

    public CandidateRequest(String candidateCode, String name, String party) {
        this.candidateCode = candidateCode;
        this.name = name;
        this.party = party;
    }

    public String getCandidateCode() {
        return candidateCode;
    }

    public void setCandidateCode(String candidateCode) {
        this.candidateCode = candidateCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getParty() {
        return party;
    }

    public void setParty(String party) {
        this.party = party;
    }
}
