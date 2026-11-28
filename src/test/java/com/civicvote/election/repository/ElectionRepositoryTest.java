package com.civicvote.election.repository;

import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import javax.validation.ConstraintViolationException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Election <-> Candidate relationship, cascades and query methods on H2. */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ElectionRepositoryTest {

    @Autowired
    private ElectionRepository electionRepository;

    @Autowired
    private CandidateRepository candidateRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void savingElectionCascadesToCandidates() {
        Election election = electionWith("General", "CAND-B", "CAND-A");

        electionRepository.saveAndFlush(election);
        entityManager.clear();

        Election loaded = electionRepository.findByIdWithCandidates(election.getElectionId()).orElseThrow();
        assertEquals(2, loaded.getCandidates().size());
        assertEquals("CAND-A", loaded.getCandidates().get(0).getCandidateCode());
        assertEquals(loaded.getElectionId(), loaded.getCandidates().get(0).getElection().getElectionId());
    }

    @Test
    void fetchJoinReturnsEachElectionOnce() {
        electionRepository.saveAndFlush(electionWith("First", "CAND-A", "CAND-B", "CAND-C"));
        electionRepository.saveAndFlush(electionWith("Second", "CAND-A"));
        entityManager.clear();

        List<Election> all = electionRepository.findAllWithCandidates();

        assertEquals(2, all.size());
        assertEquals(3, all.get(0).getCandidates().size());
    }

    @Test
    void deletingElectionDeletesItsCandidates() {
        Election election = electionRepository.saveAndFlush(electionWith("General", "CAND-A"));

        electionRepository.delete(election);
        electionRepository.flush();

        assertEquals(0, candidateRepository.count());
    }

    @Test
    void removingCandidateFromElectionDeletesOrphan() {
        Election election = electionRepository.saveAndFlush(electionWith("General", "CAND-A", "CAND-B"));

        election.removeCandidate(election.getCandidates().get(0));
        electionRepository.flush();

        assertEquals(1, candidateRepository.countByElectionElectionId(election.getElectionId()));
    }

    @Test
    void derivedQueryMethods() {
        Election open = electionWith("Open one", "CAND-A");
        open.setStatus("OPEN");
        electionRepository.saveAndFlush(open);
        electionRepository.saveAndFlush(electionWith("Pending one", "CAND-A"));

        assertEquals(1, electionRepository.findByStatusWithCandidates("OPEN").size());
        assertEquals(1, electionRepository.countByStatus("PENDING"));
        assertTrue(electionRepository.existsByElectionNameIgnoreCaseAndElectionDate("OPEN ONE", "2026-11-15"));
        assertFalse(electionRepository.existsByElectionNameIgnoreCaseAndElectionDateAndElectionIdNot(
                "Open one", "2026-11-15", open.getElectionId()));
        assertTrue(candidateRepository.existsByElectionElectionIdAndCandidateCodeIgnoreCase(open.getElectionId(), "cand-a"));
    }

    @Test
    void candidateCodeIsUniqueWithinElection() {
        Election election = electionWith("General", "CAND-A");
        election.addCandidate(new Candidate("CAND-A", "Someone else", null));

        assertThrows(DataIntegrityViolationException.class, () -> electionRepository.saveAndFlush(election));
    }

    @Test
    void entityValidationAlsoGuardsThePersistenceLayer() {
        assertThrows(ConstraintViolationException.class,
                () -> electionRepository.saveAndFlush(new Election("General 2026", "2026-11-15", "UNKNOWN")));
    }

    private static Election electionWith(String name, String... codes) {
        Election election = new Election(name, "2026-11-15", "PENDING");
        for (String code : codes) {
            election.addCandidate(new Candidate(code, "Candidate " + code, null));
        }
        return election;
    }
}
