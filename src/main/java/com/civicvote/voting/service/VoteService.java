package com.civicvote.voting.service;

import com.civicvote.common.security.AuthenticatedUser;
import com.civicvote.common.web.ApiException;
import com.civicvote.voting.client.ElectionClient;
import com.civicvote.voting.client.ElectionSnapshot;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.repository.VoteRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Vote casting rules: the voter votes as themselves, only in elections listed in
 * their token, only while the election is OPEN, only for a standing candidate,
 * and only once (also enforced by a database unique constraint).
 */
@Service
public class VoteService {

    private final VoteRepository voteRepository;
    private final ElectionClient electionClient;

    public VoteService(VoteRepository voteRepository, ElectionClient electionClient) {
        this.voteRepository = voteRepository;
        this.electionClient = electionClient;
    }

    @Transactional
    @CacheEvict(value = VoteQueryService.VOTES_BY_ELECTION_CACHE, key = "#p0.electionId")
    public Vote castVote(Vote vote, AuthenticatedUser voter) {
        if (!vote.getVoterId().equals(voter.getId())) {
            throw ApiException.forbidden("voterId does not match authenticated voter");
        }
        if (!voter.isEligibleFor(vote.getElectionId())) {
            throw ApiException.forbidden("voter is not eligible for this election");
        }
        ElectionSnapshot election = electionClient.findElection(vote.getElectionId(), voter.bearerHeader())
                .orElseThrow(() -> ApiException.notFound("election " + vote.getElectionId() + " not found"));
        if (!election.isOpen()) {
            throw ApiException.conflict("election is not open for voting (status " + election.getStatus() + ")");
        }
        if (!election.hasCandidate(vote.getCandidateId())) {
            throw ApiException.badRequest("candidate " + vote.getCandidateId() + " is not standing in election "
                    + vote.getElectionId());
        }
        if (voteRepository.existsByElectionIdAndVoterId(vote.getElectionId(), voter.getId())) {
            throw ApiException.conflict("a vote has already been recorded for this election");
        }
        // Treat request JSON as new vote data, never as an entity update or trusted audit metadata.
        vote.setVoteId(null);
        vote.setTimestamp(null);
        vote.setVoteHash(null);
        try {
            return voteRepository.saveAndFlush(vote);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("a vote has already been recorded for this election");
        }
    }

    @Transactional(readOnly = true)
    public Vote getVote(Long voteId, AuthenticatedUser user) {
        Vote vote = voteRepository.findById(voteId)
                .orElseThrow(() -> ApiException.notFound("vote " + voteId + " not found"));
        if (!vote.getVoterId().equals(user.getId()) && !user.isAdmin()) {
            throw ApiException.forbidden("voters may only read their own votes");
        }
        return vote;
    }

    @Transactional(readOnly = true)
    public List<Vote> getVotesByVoter(String voterId, AuthenticatedUser user) {
        if (!voterId.equals(user.getId()) && !user.isAdmin()) {
            throw ApiException.forbidden("voters may only read their own votes");
        }
        return voteRepository.findByVoterIdOrderByVoteIdAsc(voterId);
    }
}
