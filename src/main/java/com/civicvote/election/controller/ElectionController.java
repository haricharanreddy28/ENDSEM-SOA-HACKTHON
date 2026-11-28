package com.civicvote.election.controller;

import com.civicvote.election.dto.ElectionCreateRequest;
import com.civicvote.election.dto.ElectionResponse;
import com.civicvote.election.dto.ElectionUpdateRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.util.List;

/**
 * Elections: anyone signed in can read; only administrators create, update or delete.
 */
@RestController
@RequestMapping("/elections")
public class ElectionController {

    private final ElectionService electionService;

    public ElectionController(ElectionService electionService) {
        this.electionService = electionService;
    }

    @GetMapping
    public ResponseEntity<List<ElectionResponse>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(electionService.list(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ElectionResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(electionService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ElectionResponse> create(@Valid @RequestBody ElectionCreateRequest request) {
        ElectionResponse created = electionService.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.getElectionId()).toUri()).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ElectionResponse> update(@PathVariable Long id, @Valid @RequestBody ElectionUpdateRequest request) {
        return ResponseEntity.ok(electionService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        electionService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
