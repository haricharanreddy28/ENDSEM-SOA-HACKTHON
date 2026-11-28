package com.civicvote.election.entity;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.OneToMany;
import javax.persistence.OrderBy;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;

/**
 * An election and its candidates (one-to-many, cascaded, orphans removed).
 * Lifecycle: PENDING -> OPEN -> CLOSED.
 */
@Entity
@Table(name = "elections", uniqueConstraints = @UniqueConstraint(
        name = "uk_election_name_date", columnNames = {"election_name", "election_date"}))
public class Election {

    public static final String PENDING = "PENDING";
    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "election_id")
    private Long electionId;

    @NotBlank(message = "electionName is required")
    @Size(max = 200, message = "electionName must be at most 200 characters")
    @Column(name = "election_name", nullable = false)
    private String electionName;

    @NotBlank(message = "electionDate is required")
    @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}", message = "electionDate must use the yyyy-MM-dd format")
    @Column(name = "election_date", nullable = false)
    private String electionDate;

    @NotNull(message = "status is required")
    @Pattern(regexp = "PENDING|OPEN|CLOSED", message = "status must be PENDING, OPEN or CLOSED")
    @Column(name = "status", nullable = false)
    private String status = PENDING;

    @OneToMany(mappedBy = "election", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("candidateCode ASC")
    private List<Candidate> candidates = new ArrayList<>();

    public Election() {
    }

    public Election(String electionName, String electionDate, String status) {
        this.electionName = electionName;
        this.electionDate = electionDate;
        this.status = status;
    }

    /** Keeps both sides of the relationship in sync. */
    public void addCandidate(Candidate candidate) {
        candidates.add(candidate);
        candidate.setElection(this);
    }

    public void removeCandidate(Candidate candidate) {
        candidates.remove(candidate);
        candidate.setElection(null);
    }

    public Long getElectionId() {
        return electionId;
    }

    public void setElectionId(Long electionId) {
        this.electionId = electionId;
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

    public List<Candidate> getCandidates() {
        return candidates;
    }

    @Override
    public String toString() {
        return "Election{electionId=" + electionId + ", electionName='" + electionName + "', electionDate='"
                + electionDate + "', status='" + status + "'}";
    }
}
