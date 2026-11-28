package com.civicvote.auth.model;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/** Login request body. */
public class AuthRequest {

    @NotBlank(message = "voterId is required")
    @Size(max = 128, message = "voterId must be at most 128 characters")
    private String voterId;

    @NotBlank(message = "password is required")
    @Size(max = 1024, message = "password is too long")
    private String password;

    public AuthRequest() {
    }

    public AuthRequest(String voterId, String password) {
        this.voterId = voterId;
        this.password = password;
    }

    public String getVoterId() {
        return voterId;
    }

    public void setVoterId(String voterId) {
        this.voterId = voterId;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @Override
    public String toString() {
        return "AuthRequest{voterId='[PROTECTED]', password='[PROTECTED]'}";
    }
}
