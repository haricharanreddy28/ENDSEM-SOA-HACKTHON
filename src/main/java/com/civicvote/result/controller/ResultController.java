package com.civicvote.result.controller;

import com.civicvote.result.entity.Result;
import com.civicvote.result.service.ResultService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.util.List;

/**
 * Published results. Each result carries a unique CERT-&lt;uuid&gt; identifier;
 * it is a reference number, not a cryptographic proof.
 */
@RestController
@RequestMapping("/results")
public class ResultController {

    private final ResultService resultService;

    public ResultController(ResultService resultService) {
        this.resultService = resultService;
    }

    @GetMapping
    public ResponseEntity<List<Result>> getAll() {
        return ResponseEntity.ok(resultService.all());
    }

    @GetMapping("/{resultId}")
    public ResponseEntity<Result> get(@PathVariable Long resultId) {
        return ResponseEntity.ok(resultService.get(resultId));
    }

    @GetMapping("/election/{electionId}")
    public ResponseEntity<List<Result>> getByElection(@PathVariable Long electionId) {
        return ResponseEntity.ok(resultService.byElection(electionId));
    }

    /** Counts the votes of a CLOSED election (Election + Voting services) and publishes them. */
    @PostMapping("/election/{electionId}/tally")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Result>> tally(@PathVariable Long electionId,
                                              @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resultService.tally(electionId, authorization));
    }

    /** Manual entry (e.g. paper ballots counted elsewhere). */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Result> create(@Valid @RequestBody Result result) {
        Result saved = resultService.create(result);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(saved.getResultId()).toUri()).body(saved);
    }

    @PutMapping("/{resultId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Result> update(@PathVariable Long resultId, @Valid @RequestBody Result changes) {
        return ResponseEntity.ok(resultService.update(resultId, changes));
    }

    @DeleteMapping("/{resultId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long resultId) {
        resultService.delete(resultId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/election/{electionId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteByElection(@PathVariable Long electionId) {
        resultService.deleteByElection(electionId);
        return ResponseEntity.noContent().build();
    }
}
