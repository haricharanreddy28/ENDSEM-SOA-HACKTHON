package com.civicvote.result.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.PositiveOrZero;
import javax.validation.constraints.Size;

import java.util.UUID;

@Entity
@Table(name = "results")
public class Result {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "result_id")
    private Long resultId;

    @NotNull(message = "electionId is required")
    @Positive(message = "electionId must be positive")
    @Column(name = "election_id", nullable = false)
    private Long electionId;

    @NotBlank(message = "candidateId is required")
    @Size(max = 64, message = "candidateId must be at most 64 characters")
    @Column(name = "candidate_id", nullable = false)
    private String candidateId;

    @NotBlank(message = "candidateName is required")
    @Size(max = 200, message = "candidateName must be at most 200 characters")
    @Column(name = "candidate_name", nullable = false)
    private String candidateName;

    @NotNull(message = "voteCount is required")
    @PositiveOrZero(message = "voteCount must not be negative")
    @Column(name = "vote_count", nullable = false)
    private Long voteCount;

    @Column(name = "audit_certificate", nullable = false)
    private String auditCertificate;

    public Result() {
    }

    public Result(Long electionId, String candidateId, String candidateName, Long voteCount) {
        this.electionId = electionId;
        this.candidateId = candidateId;
        this.candidateName = candidateName;
        this.voteCount = voteCount;
        generateAuditCertificate();
    }

    /**
     * Ensures every persisted result carries a unique audit certificate,
     * even when the entity arrives via setters (e.g. Jackson deserialization).
     */
    @PrePersist
    public void generateAuditCertificate() {
        if (this.auditCertificate == null) {
            this.auditCertificate = "CERT-" + UUID.randomUUID();
        }
    }

    public Long getResultId() {
        return resultId;
    }

    public void setResultId(Long resultId) {
        this.resultId = resultId;
    }

    public Long getElectionId() {
        return electionId;
    }

    public void setElectionId(Long electionId) {
        this.electionId = electionId;
    }

    public String getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(String candidateId) {
        this.candidateId = candidateId;
    }

    public String getCandidateName() {
        return candidateName;
    }

    public void setCandidateName(String candidateName) {
        this.candidateName = candidateName;
    }

    public Long getVoteCount() {
        return voteCount;
    }

    public void setVoteCount(Long voteCount) {
        this.voteCount = voteCount;
    }

    public String getAuditCertificate() {
        return auditCertificate;
    }

    public void setAuditCertificate(String auditCertificate) {
        this.auditCertificate = auditCertificate;
    }

    @Override
    public String toString() {
        return "Result{" +
                "resultId=" + resultId +
                ", electionId=" + electionId +
                ", candidateId='" + candidateId + '\'' +
                ", candidateName='" + candidateName + '\'' +
                ", voteCount=" + voteCount +
                ", auditCertificate='" + auditCertificate + '\'' +
                '}';
    }
}
