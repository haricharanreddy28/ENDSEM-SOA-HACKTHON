package com.civicvote.auth.repository;

import com.civicvote.auth.entity.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** JPA mapping and query methods of the Auth Service against an in-memory H2 database. */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountRepositoryTest {

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void persistsAccountWithEligibleElectionsCollection() {
        accountRepository.saveAndFlush(new Account("voter-1", "hash", "VOTER", Set.of(1L, 2L)));

        Account loaded = accountRepository.findById("voter-1").orElseThrow();

        assertEquals(Set.of(1L, 2L), loaded.getEligibleElectionIds());
        assertNotNull(loaded.getCreatedAt());
    }

    @Test
    void derivedAndCustomQueries() {
        accountRepository.saveAndFlush(new Account("admin-1", "hash", "ADMIN", Set.of()));
        accountRepository.saveAndFlush(new Account("voter-b", "hash", "VOTER", Set.of(1L)));
        accountRepository.saveAndFlush(new Account("voter-a", "hash", "VOTER", Set.of(1L, 2L)));

        assertTrue(accountRepository.existsByRole("ADMIN"));
        assertEquals("voter-a,voter-b", accountRepository.findByRoleOrderByAccountIdAsc("VOTER").stream()
                .map(Account::getAccountId).collect(Collectors.joining(",")));
        assertEquals(1, accountRepository.findVotersEligibleFor(2L).size());
        assertTrue(accountRepository.findVotersEligibleFor(3L).isEmpty());
    }

    @Test
    void deletingAccountRemovesItsElectionRows() {
        accountRepository.saveAndFlush(new Account("voter-1", "hash", "VOTER", Set.of(1L)));

        accountRepository.deleteById("voter-1");
        accountRepository.flush();

        assertFalse(accountRepository.existsById("voter-1"));
        assertTrue(accountRepository.findVotersEligibleFor(1L).isEmpty());
    }
}
