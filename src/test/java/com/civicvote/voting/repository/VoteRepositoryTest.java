package com.civicvote.voting.repository;

import com.civicvote.common.security.TestTokens;
import com.civicvote.voting.entity.Vote;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real JPA mappings and queries against an in-memory H2 database. */
@DataJpaTest(properties = {"spring.datasource.url=jdbc:h2:mem:voting;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=TIMESTAMP,VALUE", "spring.jpa.hibernate.ddl-auto=create-drop", "jwt.secret=" + TestTokens.SECRET})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class VoteRepositoryTest {

    @Autowired
    private VoteRepository voteRepository;

    @Test
    void persistingVoteGeneratesIntegrityHashAndTimestamp() {
        Vote vote = new Vote(1L, "voter-1", "CAND-A");
        vote.setVoteHash(null);
        vote.setTimestamp(null);

        Vote saved = voteRepository.saveAndFlush(vote);

        assertNotNull(saved.getVoteId());
        assertNotNull(saved.getTimestamp());
        assertTrue(saved.getVoteHash().matches("[0-9a-f]{64}"));
    }

    @Test
    void databaseRejectsSecondVoteBySameVoterInSameElection() {
        voteRepository.saveAndFlush(new Vote(1L, "voter-1", "CAND-A"));

        assertThrows(DataIntegrityViolationException.class,
                () -> voteRepository.saveAndFlush(new Vote(1L, "voter-1", "CAND-B")));
    }

    @Test
    void sameVoterMayVoteInDifferentElections() {
        voteRepository.saveAndFlush(new Vote(1L, "voter-1", "CAND-A"));
        voteRepository.saveAndFlush(new Vote(2L, "voter-1", "CAND-A"));

        assertTrue(voteRepository.existsByElectionIdAndVoterId(1L, "voter-1"));
        assertTrue(voteRepository.existsByElectionIdAndVoterId(2L, "voter-1"));
        assertFalse(voteRepository.existsByElectionIdAndVoterId(3L, "voter-1"));
        assertEquals(2, voteRepository.findByVoterIdOrderByVoteIdAsc("voter-1").size());
    }

    @Test
    void countsVotesPerCandidate() {
        voteRepository.saveAndFlush(new Vote(1L, "voter-1", "CAND-A"));
        voteRepository.saveAndFlush(new Vote(1L, "voter-2", "CAND-B"));
        voteRepository.saveAndFlush(new Vote(1L, "voter-3", "CAND-A"));
        voteRepository.saveAndFlush(new Vote(2L, "voter-4", "CAND-B"));

        List<Object[]> rows = voteRepository.countVotesByCandidate(1L);

        assertEquals(2, rows.size());
        assertArrayEquals(new Object[]{"CAND-A", 2L}, rows.get(0));
        assertArrayEquals(new Object[]{"CAND-B", 1L}, rows.get(1));
        assertEquals(3, voteRepository.findByElectionId(1L).size());
    }
}
