package com.civicvote.voting.service;

import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.repository.VoteRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read side of the Voting Service. Election-wide vote lists are cached in
 * Redis ("votesByElection") and evicted by VotingController when a vote is cast.
 */
@Service
public class VoteQueryService {

    public static final String VOTES_BY_ELECTION_CACHE = "votesByElection";

    private final VoteRepository voteRepository;

    public VoteQueryService(VoteRepository voteRepository) {
        this.voteRepository = voteRepository;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = VOTES_BY_ELECTION_CACHE, key = "#electionId")
    public List<Vote> findByElection(Long electionId) {
        // ArrayList is Serializable, so the list can be stored in Redis.
        return new ArrayList<>(voteRepository.findByElectionId(electionId));
    }

    @Transactional(readOnly = true)
    public Map<String, Long> tallyByCandidate(Long electionId) {
        Map<String, Long> tally = new LinkedHashMap<>();
        for (Object[] row : voteRepository.countVotesByCandidate(electionId)) {
            tally.put((String) row[0], ((Number) row[1]).longValue());
        }
        return tally;
    }
}
