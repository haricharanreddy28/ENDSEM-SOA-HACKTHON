package com.civicvote.result.repository;

import com.civicvote.common.security.TestTokens;
import com.civicvote.result.entity.Result;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(properties = {"spring.datasource.url=jdbc:h2:mem:result;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=TIMESTAMP,VALUE", "spring.jpa.hibernate.ddl-auto=create-drop", "jwt.secret=" + TestTokens.SECRET})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ResultRepositoryTest {

    @Autowired
    private ResultRepository resultRepository;

    @Test
    void everyPersistedResultGetsItsOwnCertificate() {
        Result first = new Result(1L, "CAND-A", "Candidate A", 3L);
        Result second = new Result(1L, "CAND-B", "Candidate B", 1L);
        first.setAuditCertificate(null);
        second.setAuditCertificate(null);

        resultRepository.saveAndFlush(first);
        resultRepository.saveAndFlush(second);

        assertTrue(first.getAuditCertificate().startsWith("CERT-"));
        assertNotEquals(first.getAuditCertificate(), second.getAuditCertificate());
    }

    @Test
    void findsResultsByElection() {
        resultRepository.saveAndFlush(new Result(1L, "CAND-A", "Candidate A", 3L));
        resultRepository.saveAndFlush(new Result(2L, "CAND-A", "Candidate A", 5L));

        assertEquals(1, resultRepository.findByElectionIdOrderByVoteCountDescCandidateIdAsc(1L).size());
        assertTrue(resultRepository.existsByElectionId(2L));
        assertFalse(resultRepository.existsByElectionId(3L));
    }
}
