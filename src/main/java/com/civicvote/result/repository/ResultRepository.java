package com.civicvote.result.repository;

import com.civicvote.result.entity.Result;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ResultRepository extends JpaRepository<Result, Long> {

    /** Winner first. */
    List<Result> findByElectionIdOrderByVoteCountDescCandidateIdAsc(Long electionId);

    boolean existsByElectionId(Long electionId);

    long deleteByElectionId(Long electionId);
}
