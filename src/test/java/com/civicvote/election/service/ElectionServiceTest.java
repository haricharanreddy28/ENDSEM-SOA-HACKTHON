package com.civicvote.election.service;

import com.civicvote.common.web.ApiException;
import com.civicvote.election.dto.CandidateRequest;
import com.civicvote.election.dto.ElectionCreateRequest;
import com.civicvote.election.dto.ElectionResponse;
import com.civicvote.election.dto.ElectionUpdateRequest;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.repository.CandidateRepository;
import com.civicvote.election.repository.ElectionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests: election lifecycle and candidate rules with mocked repositories. */
@ExtendWith(MockitoExtension.class)
class ElectionServiceTest {

    @Mock
    private ElectionRepository electionRepository;

    @Mock
    private CandidateRepository candidateRepository;

    @InjectMocks
    private ElectionService electionService;

    @Test
    void newElectionStartsPendingWithItsCandidates() {
        when(electionRepository.save(any(Election.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ElectionResponse created = electionService.create(new ElectionCreateRequest("General", "2026-11-15",
                List.of(new CandidateRequest("CAND-A", "Asha", "Party A"), new CandidateRequest("CAND-B", "Ben", null))));

        assertEquals("PENDING", created.getStatus());
        assertEquals(2, created.getCandidates().size());
    }

    @Test
    void duplicateElectionNameAndDateIsConflict() {
        when(electionRepository.existsByElectionNameIgnoreCaseAndElectionDate("General", "2026-11-15")).thenReturn(true);

        ApiException e = assertThrows(ApiException.class, () -> electionService.create(
                new ElectionCreateRequest("General", "2026-11-15", List.of())));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void duplicateCandidateCodesInRequestAreRejected() {
        ApiException e = assertThrows(ApiException.class, () -> electionService.create(new ElectionCreateRequest(
                "General", "2026-11-15", List.of(new CandidateRequest("CAND-A", "A", null), new CandidateRequest("cand-a", "B", null)))));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test
    void cannotOpenElectionWithoutCandidates() {
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election("PENDING")));

        ApiException e = assertThrows(ApiException.class,
                () -> electionService.update(1L, new ElectionUpdateRequest("General", "2026-11-15", "OPEN")));

        assertEquals("add at least one candidate before opening the election", e.getMessage());
    }

    @Test
    void opensElectionThatHasCandidates() {
        Election election = election("PENDING");
        election.addCandidate(new Candidate("CAND-A", "Asha", null));
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election));
        when(electionRepository.save(election)).thenReturn(election);

        ElectionResponse updated = electionService.update(1L, new ElectionUpdateRequest("General", "2026-11-15", "OPEN"));

        assertEquals("OPEN", updated.getStatus());
    }

    @Test
    void closedElectionCannotBeReopened() {
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election("CLOSED")));

        ApiException e = assertThrows(ApiException.class,
                () -> electionService.update(1L, new ElectionUpdateRequest("General", "2026-11-15", "OPEN")));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void onlyPendingElectionsCanBeDeleted() {
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election("OPEN")));

        assertThrows(ApiException.class, () -> electionService.delete(1L));
        verify(electionRepository, never()).delete(any());
    }

    @Test
    void candidatesAreFrozenOnceElectionOpens() {
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election("OPEN")));

        ApiException e = assertThrows(ApiException.class,
                () -> electionService.addCandidate(1L, new CandidateRequest("CAND-C", "Chen", null)));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void duplicateCandidateCodeIsConflict() {
        when(electionRepository.findByIdWithCandidates(1L)).thenReturn(Optional.of(election("PENDING")));
        when(candidateRepository.existsByElectionElectionIdAndCandidateCodeIgnoreCase(1L, "CAND-A")).thenReturn(true);

        assertThrows(ApiException.class, () -> electionService.addCandidate(1L, new CandidateRequest("CAND-A", "Asha", null)));
    }

    @Test
    void missingElectionIsNotFound() {
        when(electionRepository.findByIdWithCandidates(9L)).thenReturn(Optional.empty());

        ApiException e = assertThrows(ApiException.class, () -> electionService.get(9L));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }

    @Test
    void invalidStatusFilterIsBadRequest() {
        ApiException e = assertThrows(ApiException.class, () -> electionService.list("SOMETIMES"));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    private static Election election(String status) {
        Election election = new Election("General", "2026-11-15", status);
        election.setElectionId(1L);
        return election;
    }
}
