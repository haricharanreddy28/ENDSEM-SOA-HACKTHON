package com.civicvote.voting.service;

import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.repository.VoteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Proves the @Cacheable read path: the second read is served from the cache
 * (Redis in production, an in-memory map here) without touching the database.
 */
@SpringJUnitConfig(VoteQueryServiceCacheTest.Config.class)
class VoteQueryServiceCacheTest {

    @Autowired
    private VoteQueryService voteQueryService;

    @Autowired
    private VoteRepository voteRepository;

    @Autowired
    private CacheManager cacheManager;

    @Test
    void secondReadComesFromCacheUntilEvicted() {
        reset(voteRepository);
        cacheManager.getCache(VoteQueryService.VOTES_BY_ELECTION_CACHE).clear();
        when(voteRepository.findByElectionId(7L)).thenReturn(List.of(new Vote(7L, "voter-1", "CAND-A")));

        assertEquals(1, voteQueryService.findByElection(7L).size());
        assertEquals(1, voteQueryService.findByElection(7L).size());
        verify(voteRepository, times(1)).findByElectionId(7L);

        cacheManager.getCache(VoteQueryService.VOTES_BY_ELECTION_CACHE).evict(7L);
        voteQueryService.findByElection(7L);
        verify(voteRepository, times(2)).findByElectionId(7L);
    }

    @Test
    void tallyMapsRowsToCandidateCounts() {
        when(voteRepository.countVotesByCandidate(7L)).thenReturn(List.of(
                new Object[]{"CAND-A", 2L}, new Object[]{"CAND-B", 1L}));

        assertEquals(java.util.Map.of("CAND-A", 2L, "CAND-B", 1L), voteQueryService.tallyByCandidate(7L));
    }

    // Deliberately not @Configuration: component scanning must never pick this up
    // if test classes end up on an application's classpath (e.g. Eclipse launches).
    @EnableCaching
    static class Config {
        @Bean
        VoteRepository voteRepository() {
            return mock(VoteRepository.class);
        }

        @Bean
        VoteQueryService voteQueryService(VoteRepository voteRepository) {
            return new VoteQueryService(voteRepository);
        }

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(VoteQueryService.VOTES_BY_ELECTION_CACHE);
        }
    }
}
