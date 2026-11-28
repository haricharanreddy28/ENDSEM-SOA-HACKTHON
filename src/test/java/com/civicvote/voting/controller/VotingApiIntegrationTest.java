package com.civicvote.voting.controller;

import com.civicvote.common.security.TestTokens;
import com.civicvote.common.web.ServiceUnavailableException;
import com.civicvote.voting.client.ElectionClient;
import com.civicvote.voting.client.ElectionSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: the whole Voting Service on H2. Only the remote Election
 * Service is replaced, so each of its answers (OPEN, CLOSED, missing, down) is covered.
 */
// Pinned here because test properties outrank environment variables such as JWT_SECRET.
@SpringBootTest(properties = {"jwt.secret=" + TestTokens.SECRET,
        "auth.bootstrap.admin-id=test-admin", "auth.bootstrap.admin-password=test-admin-password-123456"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VotingApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ElectionClient electionClient;

    @BeforeEach
    void electionsAreOpen() {
        when(electionClient.findElection(org.mockito.ArgumentMatchers.anyLong(), anyString()))
                .thenReturn(Optional.of(new ElectionSnapshot("OPEN", Set.of("CAND-A", "CAND-B"))));
    }

    @Test
    void voteIsStoredCountedAndReadable() throws Exception {
        mockMvc.perform(vote(101L, "alice", "CAND-A"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/votes/")))
                .andExpect(jsonPath("$.voteHash").value(matchesPattern("[0-9a-f]{64}")));
        mockMvc.perform(vote(101L, "bob", "CAND-A")).andExpect(status().isCreated());
        mockMvc.perform(vote(101L, "carol", "CAND-B")).andExpect(status().isCreated());

        mockMvc.perform(get("/votes/election/101/tally").header("Authorization", TestTokens.adminBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.CAND-A").value(2))
                .andExpect(jsonPath("$.CAND-B").value(1));
        mockMvc.perform(get("/votes/election/101").header("Authorization", TestTokens.adminBearer()))
                .andExpect(jsonPath("$", hasSize(3)));
        mockMvc.perform(get("/votes/voter/alice").header("Authorization", TestTokens.voterBearer("alice", 101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value("CAND-A"));
    }

    @Test
    void secondVoteInSameElectionIsConflict() throws Exception {
        mockMvc.perform(vote(102L, "dave", "CAND-A")).andExpect(status().isCreated());

        mockMvc.perform(vote(102L, "dave", "CAND-B"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("a vote has already been recorded for this election"));
    }

    @Test
    void unknownCandidateIsBadRequest() throws Exception {
        mockMvc.perform(vote(103L, "erin", "CAND-Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("candidate CAND-Z is not standing in election 103"));
    }

    @Test
    void closedElectionIsConflict() throws Exception {
        when(electionClient.findElection(eq(104L), anyString()))
                .thenReturn(Optional.of(new ElectionSnapshot("CLOSED", Set.of("CAND-A"))));

        mockMvc.perform(vote(104L, "frank", "CAND-A"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("election is not open for voting (status CLOSED)"));
    }

    @Test
    void missingElectionIsNotFound() throws Exception {
        when(electionClient.findElection(eq(105L), anyString())).thenReturn(Optional.empty());

        mockMvc.perform(vote(105L, "gina", "CAND-A")).andExpect(status().isNotFound());
    }

    @Test
    void electionServiceDownIs503() throws Exception {
        when(electionClient.findElection(eq(106L), anyString()))
                .thenThrow(new ServiceUnavailableException("election-service is unavailable"));

        mockMvc.perform(vote(106L, "hank", "CAND-A"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("election-service is unavailable"));
    }

    @Test
    void securityRules() throws Exception {
        mockMvc.perform(post("/votes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":1,\"voterId\":\"x\",\"candidateId\":\"CAND-A\"}"))
                .andExpect(status().isUnauthorized());
        // Admins manage elections but do not vote
        mockMvc.perform(post("/votes").header("Authorization", TestTokens.adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":1,\"voterId\":\"admin-1\",\"candidateId\":\"CAND-A\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/votes/election/1").header("Authorization", TestTokens.voterBearer("ivy", 1L)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/votes/voter/someone-else").header("Authorization", TestTokens.voterBearer("ivy", 1L)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/votes").header("Authorization", TestTokens.voterBearer("ivy", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":1,\"voterId\":\"jack\",\"candidateId\":\"CAND-A\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("voterId does not match authenticated voter"));
        mockMvc.perform(post("/votes").header("Authorization", TestTokens.voterBearer("ivy", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":2,\"voterId\":\"ivy\",\"candidateId\":\"CAND-A\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("voter is not eligible for this election"));
    }

    @Test
    void invalidVoteBodyHasFieldErrors() throws Exception {
        mockMvc.perform(post("/votes").header("Authorization", TestTokens.voterBearer("ivy", 1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"electionId\":-1,\"voterId\":\"ivy\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.candidateId").value("candidateId is required"))
                .andExpect(jsonPath("$.fields.electionId").value("electionId must be positive"));
        mockMvc.perform(get("/votes/999999").header("Authorization", TestTokens.adminBearer()))
                .andExpect(status().isNotFound());
    }

    private static org.springframework.test.web.servlet.RequestBuilder vote(long electionId, String voterId, String candidate) {
        return post("/votes").header("Authorization", TestTokens.voterBearer(voterId, electionId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"electionId\":" + electionId + ",\"voterId\":\"" + voterId + "\",\"candidateId\":\"" + candidate + "\"}");
    }
}
