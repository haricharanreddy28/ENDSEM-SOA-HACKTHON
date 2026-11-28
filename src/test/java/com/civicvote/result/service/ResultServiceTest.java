package com.civicvote.result.service;

import com.civicvote.common.web.ApiException;
import com.civicvote.result.client.ElectionClient;
import com.civicvote.result.client.ElectionInfo;
import com.civicvote.result.client.VotingClient;
import com.civicvote.result.entity.Result;
import com.civicvote.result.repository.ResultRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests: result tallying and correction rules with mocked collaborators. */
@ExtendWith(MockitoExtension.class)
class ResultServiceTest {

    @Mock
    private ResultRepository resultRepository;

    @Mock
    private ElectionClient electionClient;

    @Mock
    private VotingClient votingClient;

    @InjectMocks
    private ResultService resultService;

    @Test
    void tallyUsesCandidateNamesFromElectionService() {
        Map<String, Long> tally = new LinkedHashMap<>();
        tally.put("CAND-A", 3L);
        tally.put("CAND-B", 1L);
        when(electionClient.findElection(7L, "Bearer t")).thenReturn(Optional.of(
                new ElectionInfo("CLOSED", Map.of("CAND-A", "Asha Rao", "CAND-B", "Ben Thomas"))));
        when(votingClient.tallyVotes(7L, "Bearer t")).thenReturn(tally);
        when(resultRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<Result> results = resultService.tally(7L, "Bearer t");

        assertEquals(2, results.size());
        assertEquals("Asha Rao", results.get(0).getCandidateName());
        assertEquals(3L, results.get(0).getVoteCount());
        assertTrue(results.get(0).getAuditCertificate().startsWith("CERT-"));
    }

    @Test
    void candidatesWithoutVotesAreIncludedWithZero() {
        when(electionClient.findElection(7L, "Bearer t")).thenReturn(Optional.of(
                new ElectionInfo("CLOSED", Map.of("CAND-A", "Asha Rao", "CAND-B", "Ben Thomas"))));
        when(votingClient.tallyVotes(7L, "Bearer t")).thenReturn(Map.of("CAND-B", 2L));
        when(resultRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<Result> results = resultService.tally(7L, "Bearer t");

        assertEquals(2, results.size());
        assertEquals("CAND-A", results.get(0).getCandidateId());
        assertEquals(0L, results.get(0).getVoteCount());
    }

    @Test
    void tallyRequiresClosedElection() {
        when(electionClient.findElection(7L, "Bearer t")).thenReturn(Optional.of(new ElectionInfo("OPEN", Map.of())));

        ApiException e = assertThrows(ApiException.class, () -> resultService.tally(7L, "Bearer t"));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        verifyNoInteractions(votingClient);
    }

    @Test
    void tallyOnlyOnce() {
        when(electionClient.findElection(7L, "Bearer t")).thenReturn(Optional.of(new ElectionInfo("CLOSED", Map.of())));
        when(resultRepository.existsByElectionId(7L)).thenReturn(true);

        assertThrows(ApiException.class, () -> resultService.tally(7L, "Bearer t"));
        verifyNoInteractions(votingClient);
    }

    @Test
    void unknownElectionIsNotFound() {
        when(electionClient.findElection(7L, "Bearer t")).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> resultService.tally(7L, "Bearer t")).getStatus());
    }

    @Test
    void correctionKeepsCertificateAndElection() {
        Result existing = new Result(7L, "CAND-A", "Asha", 3L);
        String certificate = existing.getAuditCertificate();
        when(resultRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(resultRepository.save(existing)).thenReturn(existing);

        Result updated = resultService.update(1L, new Result(7L, "CAND-A", "Asha Rao", 4L));

        assertEquals(4L, updated.getVoteCount());
        assertEquals("Asha Rao", updated.getCandidateName());
        assertEquals(certificate, updated.getAuditCertificate());
    }

    @Test
    void correctionCannotMoveResultToAnotherElection() {
        when(resultRepository.findById(1L)).thenReturn(Optional.of(new Result(7L, "CAND-A", "Asha", 3L)));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> resultService.update(1L, new Result(8L, "CAND-A", "Asha", 3L))).getStatus());
    }

    @Test
    void withdrawingMissingResultsIsNotFound() {
        when(resultRepository.deleteByElectionId(7L)).thenReturn(0L);

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> resultService.deleteByElection(7L)).getStatus());
    }
}
