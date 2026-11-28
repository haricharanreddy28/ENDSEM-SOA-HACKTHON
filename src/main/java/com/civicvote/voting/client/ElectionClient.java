package com.civicvote.voting.client;

import com.civicvote.common.web.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Calls the Election Service through Eureka (http://election-service) to get an
 * election's status and candidates before a vote is accepted. The caller's
 * bearer token is forwarded because every service verifies the JWT itself.
 */
@Component
public class ElectionClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public ElectionClient(RestTemplate restTemplate,
                          @Value("${services.election.url:http://election-service}") String baseUrl) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl;
    }

    /**
     * @return the election's status and candidate codes, or empty if the election does not exist
     * @throws ServiceUnavailableException if the Election Service cannot be reached or fails
     */
    @SuppressWarnings("rawtypes")
    public Optional<ElectionSnapshot> findElection(Long electionId, String authorization) {
        HttpHeaders headers = new HttpHeaders();
        // Ask for JSON explicitly: XML support is also on the classpath (via Eureka).
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        try {
            ResponseEntity<Map> response = restTemplate.exchange(baseUrl + "/elections/{id}", HttpMethod.GET,
                    new HttpEntity<>(headers), Map.class, electionId);
            Map body = response.getBody();
            if (body == null || !(body.get("status") instanceof String)) {
                throw new ServiceUnavailableException("election-service returned an invalid response");
            }
            Set<String> codes = new HashSet<>();
            if (body.get("candidates") instanceof List) {
                for (Object candidate : (List) body.get("candidates")) {
                    if (candidate instanceof Map && ((Map) candidate).get("candidateCode") instanceof String) {
                        codes.add((String) ((Map) candidate).get("candidateCode"));
                    }
                }
            }
            return Optional.of(new ElectionSnapshot((String) body.get("status"), codes));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("election-service is unavailable", e);
        }
    }
}
