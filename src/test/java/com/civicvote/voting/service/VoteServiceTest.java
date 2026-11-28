package com.civicvote.voting.service;

import com.civicvote.common.security.AuthenticatedUser;
import com.civicvote.common.security.TestTokens;
import com.civicvote.common.web.ApiException;
import com.civicvote.common.web.ServiceUnavailableException;
import com.civicvote.voting.client.ElectionClient;
import com.civicvote.voting.client.ElectionSnapshot;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.repository.VoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests: every vote-casting rule, with the repository and Election client mocked. */
@ExtendWith(MockitoExtension.class)
class VoteServiceTest {

    private final AuthenticatedUser voter = TestTokens.voter("voter-1", 7L);

    @Mock
    private VoteRepository voteRepository;

    @Mock
    private ElectionClient electionClient;

    @InjectMocks
    private VoteService voteService;

    @Test
    void eligibleVoterVotesInOpenElection() {
        electionIs("OPEN");
        when(voteRepository.saveAndFlush(any(Vote.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Vote vote = vote("voter-1", "CAND-A");
        vote.setVoteHash("client-supplied");

        Vote saved = voteService.castVote(vote, voter);

        assertNull(saved.getVoteHash(), "client-supplied audit fields are discarded before saving");
        verify(electionClient).findElection(7L, voter.bearerHeader());
    }

    @Test
    void cannotVoteAsSomeoneElse() {
        assertStatus(HttpStatus.FORBIDDEN, () -> voteService.castVote(vote("voter-2", "CAND-A"), voter));
        verifyNoInteractions(electionClient);
    }

    @Test
    void cannotVoteInElectionNotInToken() {
        Vote vote = vote("voter-1", "CAND-A");
        vote.setElectionId(8L);

        assertStatus(HttpStatus.FORBIDDEN, () -> voteService.castVote(vote, voter));
    }

    @Test
    void unknownElectionIsNotFound() {
        when(electionClient.findElection(eq(7L), anyString())).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> voteService.castVote(vote("voter-1", "CAND-A"), voter));
    }

    @Test
    void closedElectionRejectsVotes() {
        electionIs("CLOSED");

        assertStatus(HttpStatus.CONFLICT, () -> voteService.castVote(vote("voter-1", "CAND-A"), voter));
    }

    @Test
    void unknownCandidateIsBadRequest() {
        electionIs("OPEN");

        assertStatus(HttpStatus.BAD_REQUEST, () -> voteService.castVote(vote("voter-1", "CAND-Z"), voter));
        verify(voteRepository, never()).saveAndFlush(any());
    }

    @Test
    void secondVoteIsConflict() {
        electionIs("OPEN");
        when(voteRepository.existsByElectionIdAndVoterId(7L, "voter-1")).thenReturn(true);

        assertStatus(HttpStatus.CONFLICT, () -> voteService.castVote(vote("voter-1", "CAND-A"), voter));
    }

    @Test
    void concurrentDuplicateCaughtByUniqueConstraintIsConflict() {
        electionIs("OPEN");
        when(voteRepository.saveAndFlush(any(Vote.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertStatus(HttpStatus.CONFLICT, () -> voteService.castVote(vote("voter-1", "CAND-A"), voter));
    }

    @Test
    void electionServiceOutageIs503() {
        when(electionClient.findElection(eq(7L), anyString())).thenThrow(new ServiceUnavailableException("down"));

        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> voteService.castVote(vote("voter-1", "CAND-A"), voter));
    }

    @Test
    void votersReadOnlyTheirOwnVotes() {
        assertStatus(HttpStatus.FORBIDDEN, () -> voteService.getVotesByVoter("voter-2", voter));
        Vote other = vote("voter-2", "CAND-A");
        when(voteRepository.findById(5L)).thenReturn(Optional.of(other));
        assertStatus(HttpStatus.FORBIDDEN, () -> voteService.getVote(5L, voter));
        assertEquals(other, voteService.getVote(5L, TestTokens.admin()));
    }

    private void electionIs(String status) {
        when(electionClient.findElection(eq(7L), anyString()))
                .thenReturn(Optional.of(new ElectionSnapshot(status, Set.of("CAND-A", "CAND-B"))));
    }

    private static Vote vote(String voterId, String candidate) {
        return new Vote(7L, voterId, candidate);
    }

    private static void assertStatus(HttpStatus expected, org.junit.jupiter.api.function.Executable call) {
        assertEquals(expected, assertThrows(ApiException.class, call).getStatus());
    }
}
