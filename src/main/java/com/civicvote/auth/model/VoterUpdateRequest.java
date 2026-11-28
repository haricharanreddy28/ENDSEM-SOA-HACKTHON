package com.civicvote.auth.model;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

/** Body of PUT /auth/voters/{voterId}; every field is optional. */
public class VoterUpdateRequest {

    @Size(min = 1, max = 10000, message = "eligibleElectionIds must contain at least one election")
    private List<@NotNull @Positive(message = "election ids must be positive") Long> eligibleElectionIds;

    private Boolean enabled;

    @Size(min = 12, max = 1024, message = "password must be at least 12 characters")
    private String password;

    public List<Long> getEligibleElectionIds() {
        return eligibleElectionIds;
    }

    public void setEligibleElectionIds(List<Long> eligibleElectionIds) {
        this.eligibleElectionIds = eligibleElectionIds;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @Override
    public String toString() {
        return "VoterUpdateRequest{enabled=" + enabled + ", password='[PROTECTED]'}";
    }
}
