package com.civicvote.result.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.List;

final class ClientHeaders {

    private ClientHeaders() {
    }

    /** Forwards the caller's bearer token, since every service verifies the JWT itself. */
    static HttpHeaders forward(String authorization) {
        HttpHeaders headers = new HttpHeaders();
        // Ask for JSON explicitly: XML support is also on the classpath (via Eureka).
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        return headers;
    }
}
