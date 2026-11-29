package com.civicvote.auth.controller;

import com.civicvote.auth.model.AccountResponse;
import com.civicvote.auth.model.AdminRequest;
import com.civicvote.auth.model.AuthRequest;
import com.civicvote.auth.model.AuthResponse;
import com.civicvote.auth.model.VoterRequest;
import com.civicvote.auth.model.VoterUpdateRequest;
import com.civicvote.auth.service.AuthService;
import com.civicvote.common.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Login, token validation and voter account management (admin only).
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Public: exchanges credentials for a signed HS256 JWT. */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.login(request.getVoterId(), request.getPassword()));
    }

    /** Returns the claims of the caller's own token. */
    @GetMapping("/validate")
    public ResponseEntity<Map<String, Object>> validate(@AuthenticationPrincipal AuthenticatedUser user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("voterId", user.getId());
        result.put("role", user.getRole());
        result.put("expiresAt", user.getExpiresAt());
        if (!user.isAdmin()) {
            result.put("eligibleElectionIds", user.getEligibleElectionIds());
        }
        return ResponseEntity.ok(result);
    }

    /** Administrators can add other administrators (e.g. a shared demo admin). */
    @PostMapping("/admins")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccountResponse> createAdmin(@Valid @RequestBody AdminRequest request) {
        AccountResponse created = authService.createAdmin(request);
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(created);
    }

    @PostMapping("/voters")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccountResponse> createVoter(@Valid @RequestBody VoterRequest request) {
        AccountResponse created = authService.createVoter(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.getVoterId()).toUri()).body(created);
    }

    @GetMapping("/voters")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AccountResponse>> listVoters(@RequestParam(required = false) Long electionId) {
        return ResponseEntity.ok(authService.listVoters(electionId));
    }

    @GetMapping("/voters/{voterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccountResponse> getVoter(@PathVariable String voterId) {
        return ResponseEntity.ok(authService.getVoter(voterId));
    }

    @PutMapping("/voters/{voterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccountResponse> updateVoter(@PathVariable String voterId,
                                                       @Valid @RequestBody VoterUpdateRequest request) {
        return ResponseEntity.ok(authService.updateVoter(voterId, request));
    }

    @DeleteMapping("/voters/{voterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteVoter(@PathVariable String voterId) {
        authService.deleteVoter(voterId);
        return ResponseEntity.noContent().build();
    }
}
