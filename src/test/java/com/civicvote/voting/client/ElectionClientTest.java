package com.civicvote.voting.client;

import com.civicvote.common.web.ServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Integration test of the HTTP contract between the Voting Service and the Election Service. */
class ElectionClientTest {

    private MockRestServiceServer server;
    private ElectionClient client;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new ElectionClient(restTemplate, "http://election-service");
    }

    @Test
    void readsStatusAndCandidatesAndForwardsBearerToken() {
        server.expect(requestTo("http://election-service/elections/7"))
                .andExpect(header("Authorization", "Bearer abc"))
                .andExpect(header("Accept", "application/json"))
                .andRespond(withSuccess("{\"electionId\":7,\"status\":\"OPEN\",\"candidates\":"
                        + "[{\"candidateCode\":\"CAND-A\",\"name\":\"Asha\"}]}", MediaType.APPLICATION_JSON));

        ElectionSnapshot election = client.findElection(7L, "Bearer abc").orElseThrow();

        assertTrue(election.isOpen());
        assertTrue(election.hasCandidate("CAND-A"));
        assertFalse(election.hasCandidate("CAND-Z"));
        server.verify();
    }

    @Test
    void returnsEmptyWhenElectionDoesNotExist() {
        server.expect(requestTo("http://election-service/elections/7")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertTrue(client.findElection(7L, "Bearer abc").isEmpty());
    }

    @Test
    void wrapsServerErrorsAsServiceUnavailable() {
        server.expect(requestTo("http://election-service/elections/7")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThrows(ServiceUnavailableException.class, () -> client.findElection(7L, "Bearer abc"));
    }

    @Test
    void rejectsResponseWithoutStatus() {
        server.expect(requestTo("http://election-service/elections/7"))
                .andRespond(withSuccess("{\"electionId\":7}", MediaType.APPLICATION_JSON));

        assertThrows(ServiceUnavailableException.class, () -> client.findElection(7L, "Bearer abc"));
    }
}
