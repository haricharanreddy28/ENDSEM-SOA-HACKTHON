package com.civicvote.election.service;

import com.civicvote.common.web.ApiException;
import com.civicvote.election.dto.CandidateRequest;
import com.civicvote.election.dto.CandidateResponse;
import com.civicvote.election.dto.ElectionCreateRequest;
import com.civicvote.election.dto.ElectionResponse;
import com.civicvote.election.dto.ElectionUpdateRequest;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.repository.CandidateRepository;
import com.civicvote.election.repository.ElectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Election and candidate business rules. Every public method is one database
 * transaction; DTOs are built inside it so lazy relationships are safe to read.
 *
 * Rules: elections start PENDING; candidates can only change while PENDING;
 * an election needs at least one candidate to OPEN; status moves only
 * PENDING -> OPEN -> CLOSED; only PENDING elections can be deleted.
 */
@Service
public class ElectionService {

    private final ElectionRepository electionRepository;
    private final CandidateRepository candidateRepository;

    public ElectionService(ElectionRepository electionRepository, CandidateRepository candidateRepository) {
        this.electionRepository = electionRepository;
        this.candidateRepository = candidateRepository;
    }

    @Transactional(readOnly = true)
    public List<ElectionResponse> list(String status) {
        List<Election> elections = status == null
                ? electionRepository.findAllWithCandidates()
                : electionRepository.findByStatusWithCandidates(normaliseStatus(status));
        return elections.stream().map(ElectionResponse::from).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ElectionResponse get(Long electionId) {
        return ElectionResponse.from(find(electionId));
    }

    @Transactional
    public ElectionResponse create(ElectionCreateRequest request) {
        if (electionRepository.existsByElectionNameIgnoreCaseAndElectionDate(request.getElectionName().trim(),
                request.getElectionDate())) {
            throw ApiException.conflict("an election with this name and date already exists");
        }
        requireUniqueCodes(request.getCandidates());
        Election election = new Election(request.getElectionName().trim(), request.getElectionDate(), Election.PENDING);
        for (CandidateRequest candidate : request.getCandidates()) {
            election.addCandidate(toEntity(candidate));
        }
        return ElectionResponse.from(electionRepository.save(election));
    }

    @Transactional
    public ElectionResponse update(Long electionId, ElectionUpdateRequest request) {
        Election election = find(electionId);
        String name = request.getElectionName().trim();
        if (electionRepository.existsByElectionNameIgnoreCaseAndElectionDateAndElectionIdNot(name,
                request.getElectionDate(), electionId)) {
            throw ApiException.conflict("an election with this name and date already exists");
        }
        changeStatus(election, request.getStatus());
        election.setElectionName(name);
        election.setElectionDate(request.getElectionDate());
        return ElectionResponse.from(electionRepository.save(election));
    }

    @Transactional
    public void delete(Long electionId) {
        Election election = find(electionId);
        if (!Election.PENDING.equals(election.getStatus())) {
            throw ApiException.conflict("only PENDING elections can be deleted (status " + election.getStatus() + ")");
        }
        electionRepository.delete(election);
    }

    @Transactional(readOnly = true)
    public List<CandidateResponse> listCandidates(Long electionId) {
        find(electionId);
        return candidateRepository.findByElectionElectionIdOrderByCandidateCodeAsc(electionId).stream()
                .map(CandidateResponse::from).collect(Collectors.toList());
    }

    @Transactional
    public CandidateResponse addCandidate(Long electionId, CandidateRequest request) {
        Election election = findPending(electionId);
        if (candidateRepository.existsByElectionElectionIdAndCandidateCodeIgnoreCase(electionId, request.getCandidateCode())) {
            throw ApiException.conflict("candidate " + request.getCandidateCode() + " already exists in this election");
        }
        Candidate candidate = toEntity(request);
        election.addCandidate(candidate);
        return CandidateResponse.from(candidateRepository.save(candidate));
    }

    @Transactional
    public CandidateResponse updateCandidate(Long electionId, Long candidateId, CandidateRequest request) {
        findPending(electionId);
        Candidate candidate = findCandidate(electionId, candidateId);
        if (!candidate.getCandidateCode().equalsIgnoreCase(request.getCandidateCode())
                && candidateRepository.existsByElectionElectionIdAndCandidateCodeIgnoreCase(electionId, request.getCandidateCode())) {
            throw ApiException.conflict("candidate " + request.getCandidateCode() + " already exists in this election");
        }
        candidate.setCandidateCode(request.getCandidateCode());
        candidate.setName(request.getName().trim());
        candidate.setParty(request.getParty());
        return CandidateResponse.from(candidateRepository.save(candidate));
    }

    @Transactional
    public void deleteCandidate(Long electionId, Long candidateId) {
        Election election = findPending(electionId);
        election.removeCandidate(findCandidate(electionId, candidateId));
    }

    private void changeStatus(Election election, String target) {
        String current = election.getStatus();
        if (current.equals(target)) {
            return;
        }
        boolean allowed = Election.PENDING.equals(current) && Election.OPEN.equals(target)
                || Election.OPEN.equals(current) && Election.CLOSED.equals(target);
        if (!allowed) {
            throw ApiException.conflict("cannot change status from " + current + " to " + target
                    + " (allowed: PENDING -> OPEN -> CLOSED)");
        }
        if (Election.OPEN.equals(target) && election.getCandidates().isEmpty()) {
            throw ApiException.conflict("add at least one candidate before opening the election");
        }
        election.setStatus(target);
    }

    private Election find(Long electionId) {
        return electionRepository.findByIdWithCandidates(electionId)
                .orElseThrow(() -> ApiException.notFound("election " + electionId + " not found"));
    }

    private Election findPending(Long electionId) {
        Election election = find(electionId);
        if (!Election.PENDING.equals(election.getStatus())) {
            throw ApiException.conflict("candidates can only be changed while the election is PENDING");
        }
        return election;
    }

    private Candidate findCandidate(Long electionId, Long candidateId) {
        return candidateRepository.findByCandidateIdAndElectionElectionId(candidateId, electionId)
                .orElseThrow(() -> ApiException.notFound("candidate " + candidateId + " not found in election " + electionId));
    }

    private static Candidate toEntity(CandidateRequest request) {
        return new Candidate(request.getCandidateCode(), request.getName().trim(), request.getParty());
    }

    private static void requireUniqueCodes(List<CandidateRequest> candidates) {
        Set<String> codes = new HashSet<>();
        for (CandidateRequest candidate : candidates) {
            if (!codes.add(candidate.getCandidateCode().toUpperCase(Locale.ROOT))) {
                throw ApiException.badRequest("duplicate candidateCode " + candidate.getCandidateCode());
            }
        }
    }

    private static String normaliseStatus(String status) {
        String upper = status.trim().toUpperCase(Locale.ROOT);
        if (!Set.of(Election.PENDING, Election.OPEN, Election.CLOSED).contains(upper)) {
            throw ApiException.badRequest("status must be PENDING, OPEN or CLOSED");
        }
        return upper;
    }
}
