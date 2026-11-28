package com.civicvote.result.client;

import com.civicvote.common.web.ServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Verifies the HTTP contracts the Result Service relies on. */
class ResultClientsTest {

    private MockRestServiceServer server;
    private VotingClient votingClient;
    private ElectionClient electionClient;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        votingClient = new VotingClient(restTemplate, "http://voting-service");
        electionClient = new ElectionClient(restTemplate, "http://election-service");
    }

    @Test
    void readsTallyFromVotingService() {
        server.expect(requestTo("http://voting-service/votes/election/7/tally"))
                .andExpect(header("Authorization", "Bearer admin"))
                .andRespond(withSuccess("{\"CAND-A\":2,\"CAND-B\":1}", MediaType.APPLICATION_JSON));

        Map<String, Long> tally = votingClient.tallyVotes(7L, "Bearer admin");

        assertEquals(2L, tally.get("CAND-A"));
        assertEquals(1L, tally.get("CAND-B"));
        server.verify();
    }

    @Test
    void votingServiceFailureBecomesServiceUnavailable() {
        server.expect(requestTo("http://voting-service/votes/election/7/tally"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(ServiceUnavailableException.class, () -> votingClient.tallyVotes(7L, "Bearer admin"));
    }

    @Test
    void readsElectionStatusAndCandidateNames() {
        server.expect(requestTo("http://election-service/elections/7"))
                .andRespond(withSuccess("{\"status\":\"CLOSED\",\"candidates\":[{\"candidateCode\":\"CAND-A\",\"name\":\"Asha\"}]}",
                        MediaType.APPLICATION_JSON));

        ElectionInfo election = electionClient.findElection(7L, "Bearer admin").orElseThrow();

        assertEquals("CLOSED", election.getStatus());
        assertEquals("Asha", election.candidateName("CAND-A"));
        assertEquals("CAND-X", election.candidateName("CAND-X"));
    }

    @Test
    void missingElectionIsEmpty() {
        server.expect(requestTo("http://election-service/elections/7")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertEquals(Optional.empty(), electionClient.findElection(7L, "Bearer admin"));
    }
}
