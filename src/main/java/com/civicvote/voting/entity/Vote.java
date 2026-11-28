package com.civicvote.voting.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Implements Serializable so vote lists can be safely cached in Redis.
 */
@Entity
@Table(name = "votes", uniqueConstraints = @UniqueConstraint(name = "uk_vote_election_voter", columnNames = {"election_id", "voter_id"}))
public class Vote implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_id")
    private Long voteId;

    @NotNull(message = "electionId is required")
    @Positive(message = "electionId must be positive")
    @Column(name = "election_id", nullable = false)
    private Long electionId;

    @NotBlank(message = "voterId is required")
    @Size(max = 128, message = "voterId must be at most 128 characters")
    @Column(name = "voter_id", nullable = false)
    private String voterId;

    @NotBlank(message = "candidateId is required")
    @Size(max = 64, message = "candidateId must be at most 64 characters")
    @Column(name = "candidate_id", nullable = false)
    private String candidateId;

    @Column(name = "vote_hash", nullable = false)
    private String voteHash;

    @Column(name = "timestamp", nullable = false)
    private String timestamp;

    public Vote() {
    }

    public Vote(Long electionId, String voterId, String candidateId) {
        this.electionId = electionId;
        this.voterId = voterId;
        this.candidateId = candidateId;
        generateHash();
    }

    /**
     * Runs before every insert so the hash always reflects the timestamp
     * actually persisted, even when the entity arrives via setters
     * (e.g. Jackson deserialization from the REST request body).
     */
    @PrePersist
    public void generateHash() {
        this.timestamp = String.valueOf(System.currentTimeMillis());
        this.voteHash = sha256Hex(electionId + "" + voterId + candidateId + timestamp);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) {
                    hex.append('0');
                }
                hex.append(h);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public Long getVoteId() {
        return voteId;
    }

    public void setVoteId(Long voteId) {
        this.voteId = voteId;
    }

    public Long getElectionId() {
        return electionId;
    }

    public void setElectionId(Long electionId) {
        this.electionId = electionId;
    }

    public String getVoterId() {
        return voterId;
    }

    public void setVoterId(String voterId) {
        this.voterId = voterId;
    }

    public String getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(String candidateId) {
        this.candidateId = candidateId;
    }

    public String getVoteHash() {
        return voteHash;
    }

    public void setVoteHash(String voteHash) {
        this.voteHash = voteHash;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "Vote{" +
                "voteId=" + voteId +
                ", electionId=" + electionId +
                ", voterId='[PROTECTED]'" +
                ", candidateId='[PROTECTED]'" +
                ", voteHash='[PROTECTED]'" +
                ", timestamp='" + timestamp + '\'' +
                '}';
    }
}
