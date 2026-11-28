package com.civicvote.auth.model;

public class AuthResponse {

    private String token;
    private long expiresIn;
    private String voterId;

    public AuthResponse() {
    }

    public AuthResponse(String token, long expiresIn, String voterId) {
        this.token = token;
        this.expiresIn = expiresIn;
        this.voterId = voterId;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public String getVoterId() {
        return voterId;
    }

    public void setVoterId(String voterId) {
        this.voterId = voterId;
    }

    @Override
    public String toString() {
        return "AuthResponse{" +
                "token='[PROTECTED]'" +
                ", expiresIn=" + expiresIn +
                ", voterId='[PROTECTED]'" +
                '}';
    }
}
