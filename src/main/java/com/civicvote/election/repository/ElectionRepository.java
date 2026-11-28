package com.civicvote.election.repository;

import com.civicvote.election.entity.Election;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ElectionRepository extends JpaRepository<Election, Long> {

    /** Elections with their candidates in one query (fetch join avoids N+1 selects). */
    @Query("SELECT DISTINCT e FROM Election e LEFT JOIN FETCH e.candidates ORDER BY e.electionId")
    List<Election> findAllWithCandidates();

    @Query("SELECT DISTINCT e FROM Election e LEFT JOIN FETCH e.candidates WHERE e.status = :status ORDER BY e.electionId")
    List<Election> findByStatusWithCandidates(@Param("status") String status);

    @Query("SELECT DISTINCT e FROM Election e LEFT JOIN FETCH e.candidates WHERE e.electionId = :id")
    Optional<Election> findByIdWithCandidates(@Param("id") Long id);

    boolean existsByElectionNameIgnoreCaseAndElectionDate(String electionName, String electionDate);

    boolean existsByElectionNameIgnoreCaseAndElectionDateAndElectionIdNot(String electionName, String electionDate,
                                                                          Long electionId);

    long countByStatus(String status);
}
