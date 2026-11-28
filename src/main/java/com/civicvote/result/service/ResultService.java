package com.civicvote.result.service;

import com.civicvote.common.web.ApiException;
import com.civicvote.result.client.ElectionClient;
import com.civicvote.result.client.ElectionInfo;
import com.civicvote.result.client.VotingClient;
import com.civicvote.result.entity.Result;
import com.civicvote.result.repository.ResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Result publishing. Tallying asks the Election Service (must be CLOSED, gives
 * candidate names) and the Voting Service (vote counts), then saves one row per
 * candidate in a single transaction, so a failure part-way saves nothing.
 */
@Service
public class ResultService {

    private final ResultRepository resultRepository;
    private final ElectionClient electionClient;
    private final VotingClient votingClient;

    public ResultService(ResultRepository resultRepository, ElectionClient electionClient, VotingClient votingClient) {
        this.resultRepository = resultRepository;
        this.electionClient = electionClient;
        this.votingClient = votingClient;
    }

    @Transactional
    public List<Result> tally(Long electionId, String authorization) {
        ElectionInfo election = electionClient.findElection(electionId, authorization)
                .orElseThrow(() -> ApiException.notFound("election " + electionId + " not found"));
        if (!"CLOSED".equals(election.getStatus())) {
            throw ApiException.conflict("results can only be tallied for a CLOSED election (status "
                    + election.getStatus() + ")");
        }
        if (resultRepository.existsByElectionId(electionId)) {
            throw ApiException.conflict("results have already been published for election " + electionId);
        }
        Map<String, Long> tally = votingClient.tallyVotes(electionId, authorization);
        // Every standing candidate gets a row, including those with zero votes.
        Set<String> codes = new LinkedHashSet<>(election.candidateCodes());
        codes.addAll(tally.keySet());
        if (codes.isEmpty()) {
            throw ApiException.conflict("election " + electionId + " has no candidates to publish results for");
        }
        List<Result> results = new ArrayList<>();
        for (String code : codes) {
            results.add(new Result(electionId, code, election.candidateName(code), tally.getOrDefault(code, 0L)));
        }
        return resultRepository.saveAll(results);
    }

    @Transactional
    public Result create(Result result) {
        result.setResultId(null);
        result.setAuditCertificate(null);
        return resultRepository.save(result);
    }

    /** Administrative correction; the audit certificate and election stay the same. */
    @Transactional
    public Result update(Long resultId, Result changes) {
        Result result = get(resultId);
        if (!result.getElectionId().equals(changes.getElectionId())) {
            throw ApiException.badRequest("electionId of a result cannot be changed");
        }
        result.setCandidateId(changes.getCandidateId());
        result.setCandidateName(changes.getCandidateName());
        result.setVoteCount(changes.getVoteCount());
        return resultRepository.save(result);
    }

    @Transactional
    public void delete(Long resultId) {
        resultRepository.delete(get(resultId));
    }

    /** Withdraws all published results of an election so it can be tallied again. */
    @Transactional
    public long deleteByElection(Long electionId) {
        long removed = resultRepository.deleteByElectionId(electionId);
        if (removed == 0) {
            throw ApiException.notFound("no results published for election " + electionId);
        }
        return removed;
    }

    @Transactional(readOnly = true)
    public Result get(Long resultId) {
        return resultRepository.findById(resultId)
                .orElseThrow(() -> ApiException.notFound("result " + resultId + " not found"));
    }

    @Transactional(readOnly = true)
    public List<Result> byElection(Long electionId) {
        return resultRepository.findByElectionIdOrderByVoteCountDescCandidateIdAsc(electionId);
    }

    @Transactional(readOnly = true)
    public List<Result> all() {
        return resultRepository.findAll();
    }
}
