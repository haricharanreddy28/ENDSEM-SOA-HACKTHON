package com.civicvote.election.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** Body of PUT /elections/{id}: full replacement of the election's own fields. */
public class ElectionUpdateRequest {

    @NotBlank(message = "electionName is required")
    @Size(max = 200, message = "electionName must be at most 200 characters")
    private String electionName;

    @NotBlank(message = "electionDate is required")
    @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}", message = "electionDate must use the yyyy-MM-dd format")
    private String electionDate;

    @NotNull(message = "status is required")
    @Pattern(regexp = "PENDING|OPEN|CLOSED", message = "status must be PENDING, OPEN or CLOSED")
    private String status;

    public ElectionUpdateRequest() {
    }

    public ElectionUpdateRequest(String electionName, String electionDate, String status) {
        this.electionName = electionName;
        this.electionDate = electionDate;
        this.status = status;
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
}
