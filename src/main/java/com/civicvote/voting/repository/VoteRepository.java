package com.civicvote.voting.repository;

import com.civicvote.voting.entity.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VoteRepository extends JpaRepository<Vote, Long> {

    List<Vote> findByElectionId(Long electionId);

    List<Vote> findByVoterIdOrderByVoteIdAsc(String voterId);

    boolean existsByElectionIdAndVoterId(Long electionId, String voterId);

    /** Each row is {candidateId, voteCount}, ordered by candidate. */
    @Query("SELECT v.candidateId, COUNT(v) FROM Vote v WHERE v.electionId = :electionId "
            + "GROUP BY v.candidateId ORDER BY v.candidateId")
    List<Object[]> countVotesByCandidate(@Param("electionId") Long electionId);
}
