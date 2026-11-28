package com.civicvote.election.repository;

import com.civicvote.election.entity.Candidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    List<Candidate> findByElectionElectionIdOrderByCandidateCodeAsc(Long electionId);

    Optional<Candidate> findByCandidateIdAndElectionElectionId(Long candidateId, Long electionId);

    boolean existsByElectionElectionIdAndCandidateCodeIgnoreCase(Long electionId, String candidateCode);

    long countByElectionElectionId(Long electionId);
}
