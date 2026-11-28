package com.civicvote.result.controller;

import com.civicvote.common.security.TestTokens;
import com.civicvote.common.web.ServiceUnavailableException;
import com.civicvote.result.client.ElectionClient;
import com.civicvote.result.client.ElectionInfo;
import com.civicvote.result.client.VotingClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: the whole Result Service on H2, with the remote Election
 * and Voting services replaced so every inter-service outcome is covered.
 */
// Pinned here because test properties outrank environment variables such as JWT_SECRET.
@SpringBootTest(properties = {"jwt.secret=" + TestTokens.SECRET,
        "auth.bootstrap.admin-id=test-admin", "auth.bootstrap.admin-password=test-admin-password-123456"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResultApiIntegrationTest {

    private static final String ADMIN = TestTokens.adminBearer();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ElectionClient electionClient;

    @MockBean
    private VotingClient votingClient;

    @Test
    void tallyPublishesWinnerFirstThenCanBeWithdrawn() throws Exception {
        Map<String, Long> tally = new LinkedHashMap<>();
        tally.put("CAND-A", 1L);
        tally.put("CAND-B", 4L);
        when(electionClient.findElection(201L, ADMIN)).thenReturn(Optional.of(
                new ElectionInfo("CLOSED", Map.of("CAND-A", "Asha Rao", "CAND-B", "Ben Thomas"))));
        when(votingClient.tallyVotes(201L, ADMIN)).thenReturn(tally);

        mockMvc.perform(post("/results/election/201/tally").header("Authorization", ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].auditCertificate").value(startsWith("CERT-")));
        mockMvc.perform(get("/results/election/201").header("Authorization", TestTokens.voterBearer("v", 201L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateName").value("Ben Thomas"))
                .andExpect(jsonPath("$[0].voteCount").value(4));
        mockMvc.perform(post("/results/election/201/tally").header("Authorization", ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("results have already been published for election 201"));

        mockMvc.perform(delete("/results/election/201").header("Authorization", ADMIN))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/results/election/201").header("Authorization", ADMIN))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void manualResultCrud() throws Exception {
        String created = mockMvc.perform(post("/results").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":202,\"candidateId\":\"CAND-A\",\"candidateName\":\"Asha\",\"voteCount\":10}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("resultId").asLong();
        String certificate = objectMapper.readTree(created).get("auditCertificate").asText();

        mockMvc.perform(put("/results/" + id).header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":202,\"candidateId\":\"CAND-A\",\"candidateName\":\"Asha Rao\",\"voteCount\":12}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voteCount").value(12))
                .andExpect(jsonPath("$.auditCertificate").value(certificate));
        mockMvc.perform(get("/results/" + id).header("Authorization", ADMIN))
                .andExpect(jsonPath("$.candidateName").value("Asha Rao"));
        mockMvc.perform(delete("/results/" + id).header("Authorization", ADMIN))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/results/" + id).header("Authorization", ADMIN))
                .andExpect(status().isNotFound());
    }

    @Test
    void tallyRefusedWhileElectionOpen() throws Exception {
        when(electionClient.findElection(eq(203L), anyString())).thenReturn(Optional.of(new ElectionInfo("OPEN", Map.of())));

        mockMvc.perform(post("/results/election/203/tally").header("Authorization", ADMIN))
                .andExpect(status().isConflict());
        verify(votingClient, never()).tallyVotes(eq(203L), anyString());
    }

    @Test
    void unknownElectionIsNotFound() throws Exception {
        when(electionClient.findElection(eq(204L), anyString())).thenReturn(Optional.empty());

        mockMvc.perform(post("/results/election/204/tally").header("Authorization", ADMIN))
                .andExpect(status().isNotFound());
    }

    @Test
    void votingServiceDownIs503AndNothingSaved() throws Exception {
        when(electionClient.findElection(eq(205L), anyString())).thenReturn(Optional.of(new ElectionInfo("CLOSED", Map.of())));
        when(votingClient.tallyVotes(eq(205L), anyString()))
                .thenThrow(new ServiceUnavailableException("voting-service is unavailable"));

        mockMvc.perform(post("/results/election/205/tally").header("Authorization", ADMIN))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(get("/results/election/205").header("Authorization", ADMIN))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void votersCanReadButNotPublish() throws Exception {
        String voter = TestTokens.voterBearer("v", 1L);
        mockMvc.perform(get("/results").header("Authorization", voter)).andExpect(status().isOk());
        mockMvc.perform(post("/results/election/1/tally").header("Authorization", voter)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/results/1").header("Authorization", voter)).andExpect(status().isForbidden());
        mockMvc.perform(get("/results")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsNegativeVoteCount() throws Exception {
        mockMvc.perform(post("/results").header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionId\":7,\"candidateId\":\"CAND-A\",\"candidateName\":\"A\",\"voteCount\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.voteCount").value("voteCount must not be negative"));
    }
}
