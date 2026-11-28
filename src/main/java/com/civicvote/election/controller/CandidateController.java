package com.civicvote.election.controller;

import com.civicvote.election.dto.CandidateRequest;
import com.civicvote.election.dto.CandidateResponse;
import com.civicvote.election.service.ElectionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.util.List;

/**
 * Candidates as a sub-resource of an election: /elections/{electionId}/candidates.
 */
@RestController
@RequestMapping("/elections/{electionId}/candidates")
public class CandidateController {

    private final ElectionService electionService;

    public CandidateController(ElectionService electionService) {
        this.electionService = electionService;
    }

    @GetMapping
    public ResponseEntity<List<CandidateResponse>> list(@PathVariable Long electionId) {
        return ResponseEntity.ok(electionService.listCandidates(electionId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CandidateResponse> add(@PathVariable Long electionId, @Valid @RequestBody CandidateRequest request) {
        CandidateResponse created = electionService.addCandidate(electionId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.getCandidateId()).toUri()).body(created);
    }

    @PutMapping("/{candidateId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CandidateResponse> update(@PathVariable Long electionId, @PathVariable Long candidateId,
                                                    @Valid @RequestBody CandidateRequest request) {
        return ResponseEntity.ok(electionService.updateCandidate(electionId, candidateId, request));
    }

    @DeleteMapping("/{candidateId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long electionId, @PathVariable Long candidateId) {
        electionService.deleteCandidate(electionId, candidateId);
        return ResponseEntity.noContent().build();
    }
}
