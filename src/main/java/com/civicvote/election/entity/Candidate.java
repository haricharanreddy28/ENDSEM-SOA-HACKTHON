package com.civicvote.election.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * A candidate standing in one election (many-to-one). The candidateCode
 * (e.g. "CAND-A") is what voters submit and is unique within its election.
 */
@Entity
@Table(name = "candidates", uniqueConstraints = @UniqueConstraint(
        name = "uk_candidate_election_code", columnNames = {"election_id", "candidate_code"}))
public class Candidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "candidate_id")
    private Long candidateId;

    @NotBlank
    @Size(max = 64)
    @Column(name = "candidate_code", nullable = false, length = 64)
    private String candidateCode;

    @NotBlank
    @Size(max = 200)
    @Column(name = "name", nullable = false)
    private String name;

    @Size(max = 100)
    @Column(name = "party", length = 100)
    private String party;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "election_id", nullable = false)
    private Election election;

    public Candidate() {
    }

    public Candidate(String candidateCode, String name, String party) {
        this.candidateCode = candidateCode;
        this.name = name;
        this.party = party;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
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

    public Election getElection() {
        return election;
    }

    void setElection(Election election) {
        this.election = election;
    }

    @Override
    public String toString() {
        return "Candidate{candidateId=" + candidateId + ", candidateCode='" + candidateCode + "', name='" + name + "'}";
    }
}
