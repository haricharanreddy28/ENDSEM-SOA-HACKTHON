package com.civicvote.result.client;

import com.civicvote.common.web.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Calls the Voting Service through Eureka to get per-candidate vote counts.
 */
@Component
public class VotingClient {

    private static final ParameterizedTypeReference<Map<String, Long>> TALLY_TYPE =
            new ParameterizedTypeReference<Map<String, Long>>() {
            };

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public VotingClient(RestTemplate restTemplate,
                        @Value("${services.voting.url:http://voting-service}") String baseUrl) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl;
    }

    /**
     * @return candidateId to vote count for the election (empty if nobody voted)
     * @throws ServiceUnavailableException if the Voting Service cannot be reached or fails
     */
    public Map<String, Long> tallyVotes(Long electionId, String authorization) {
        try {
            Map<String, Long> tally = restTemplate.exchange(baseUrl + "/votes/election/{id}/tally", HttpMethod.GET,
                    new HttpEntity<>(ClientHeaders.forward(authorization)), TALLY_TYPE, electionId).getBody();
            return tally == null ? Map.of() : new LinkedHashMap<>(tally);
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("voting-service is unavailable", e);
        }
    }
}
