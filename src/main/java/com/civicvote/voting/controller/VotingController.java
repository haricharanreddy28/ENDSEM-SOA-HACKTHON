package com.civicvote.voting.controller;

import com.civicvote.common.security.AuthenticatedUser;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.service.VoteQueryService;
import com.civicvote.voting.service.VoteService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

/**
 * Votes are append-only: they can be cast and read, never updated or deleted,
 * so a recorded ballot cannot be altered through the API.
 */
@RestController
@RequestMapping("/votes")
public class VotingController {

    private final VoteService voteService;
    private final VoteQueryService voteQueryService;

    public VotingController(VoteService voteService, VoteQueryService voteQueryService) {
        this.voteService = voteService;
        this.voteQueryService = voteQueryService;
    }

    @PostMapping
    @PreAuthorize("hasRole('VOTER')")
    public ResponseEntity<Vote> castVote(@Valid @RequestBody Vote vote, @AuthenticationPrincipal AuthenticatedUser voter) {
        Vote saved = voteService.castVote(vote, voter);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(saved.getVoteId()).toUri()).body(saved);
    }

    @GetMapping("/{voteId}")
    public ResponseEntity<Vote> getVote(@PathVariable Long voteId, @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(voteService.getVote(voteId, user));
    }

    @GetMapping("/voter/{voterId}")
    public ResponseEntity<List<Vote>> getVotesByVoter(@PathVariable String voterId,
                                                      @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(voteService.getVotesByVoter(voterId, user));
    }

    /** All votes of an election (cached in Redis). */
    @GetMapping("/election/{electionId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Vote>> getVotesByElection(@PathVariable Long electionId) {
        return ResponseEntity.ok(voteQueryService.findByElection(electionId));
    }

    /** Vote counts per candidate; called by the Result Service when publishing results. */
    @GetMapping("/election/{electionId}/tally")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Long>> tallyElection(@PathVariable Long electionId) {
        return ResponseEntity.ok(voteQueryService.tallyByCandidate(electionId));
    }
}
