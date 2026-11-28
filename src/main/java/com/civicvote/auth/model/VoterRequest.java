package com.civicvote.auth.model;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

/** Body of POST /auth/voters (admin creates a voter account). */
public class VoterRequest {

    @NotBlank(message = "voterId is required")
    @Size(max = 128, message = "voterId must be at most 128 characters")
    @Pattern(regexp = "[A-Za-z0-9._@-]+", message = "voterId may only contain letters, digits and . _ @ -")
    private String voterId;

    @NotBlank(message = "password is required")
    @Size(min = 12, max = 1024, message = "password must be at least 12 characters")
    private String password;

    @NotEmpty(message = "eligibleElectionIds must contain at least one election")
    @Size(max = 10000, message = "too many eligibleElectionIds")
    private List<@NotNull @Positive(message = "election ids must be positive") Long> eligibleElectionIds;

    public VoterRequest() {
    }

    public VoterRequest(String voterId, String password, List<Long> eligibleElectionIds) {
        this.voterId = voterId;
        this.password = password;
        this.eligibleElectionIds = eligibleElectionIds;
    }

    public String getVoterId() {
        return voterId;
    }

    public void setVoterId(String voterId) {
        this.voterId = voterId;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public List<Long> getEligibleElectionIds() {
        return eligibleElectionIds;
    }

    public void setEligibleElectionIds(List<Long> eligibleElectionIds) {
        this.eligibleElectionIds = eligibleElectionIds;
    }

    @Override
    public String toString() {
        return "VoterRequest{voterId='[PROTECTED]', password='[PROTECTED]'}";
    }
}
