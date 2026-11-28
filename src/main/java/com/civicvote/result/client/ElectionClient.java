package com.civicvote.result.client;

import com.civicvote.common.web.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Calls the Election Service through Eureka to confirm an election is CLOSED
 * and to look up candidate names before results are published.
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
     * @return the election's status and candidate names, or empty if the election does not exist
     * @throws ServiceUnavailableException if the Election Service cannot be reached or fails
     */
    @SuppressWarnings("rawtypes")
    public Optional<ElectionInfo> findElection(Long electionId, String authorization) {
        try {
            ResponseEntity<Map> response = restTemplate.exchange(baseUrl + "/elections/{id}", HttpMethod.GET,
                    new HttpEntity<>(ClientHeaders.forward(authorization)), Map.class, electionId);
            Map body = response.getBody();
            if (body == null || !(body.get("status") instanceof String)) {
                throw new ServiceUnavailableException("election-service returned an invalid response");
            }
            Map<String, String> names = new HashMap<>();
            if (body.get("candidates") instanceof List) {
                for (Object candidate : (List) body.get("candidates")) {
                    if (candidate instanceof Map && ((Map) candidate).get("candidateCode") instanceof String) {
                        Map c = (Map) candidate;
                        names.put((String) c.get("candidateCode"),
                                c.get("name") instanceof String ? (String) c.get("name") : (String) c.get("candidateCode"));
                    }
                }
            }
            return Optional.of(new ElectionInfo((String) body.get("status"), names));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("election-service is unavailable", e);
        }
    }
}
